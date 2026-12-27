package com.example.sidequest.feature.generator

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.sidequest.core.AppPreferences
import com.example.sidequest.core.AppServices
import com.example.sidequest.core.SavedSetup
import com.example.sidequest.data.ai.AdventureAiUnavailableException
import com.example.sidequest.data.billing.BillingRepository
import com.example.sidequest.data.billing.GenerationQuota
import com.example.sidequest.data.location.DeviceLocator
import com.example.sidequest.data.ai.FirebaseAdventureGenerator
import com.example.sidequest.data.ai.StoryIdeas
import com.example.sidequest.data.ai.isAdventureGenerationTimeout
import com.example.sidequest.data.ai.isAdventureServiceBusy
import com.example.sidequest.data.ai.isBlockedBySafetyFilter
import com.example.sidequest.data.places.PhotonPlacesService
import com.example.sidequest.data.places.PlaceLookupError
import com.example.sidequest.data.places.PlaceLookupException
import com.example.sidequest.data.photo.PlacePhotoStore
import com.example.sidequest.data.quest.QuestRepository
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureRequest
import com.example.sidequest.domain.adventure.InvalidAdventureResponseException
import com.example.sidequest.domain.adventure.QuestCity
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.photo
import com.example.sidequest.domain.adventure.stops
import com.google.firebase.ai.type.APINotConfiguredException
import com.google.firebase.ai.type.ContentBlockedException
import com.google.firebase.ai.type.InvalidAPIKeyException
import com.google.firebase.ai.type.PermissionMissingException
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.SerializationException
import com.google.firebase.ai.type.ServiceDisabledException
import com.google.firebase.ai.type.UnsupportedUserLocationException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AdventureGenerationState {
    data object Idle : AdventureGenerationState
    data class Loading(val stage: GenerationStage = GenerationStage.PLACES) : AdventureGenerationState
    data class Failed(val error: AdventureGenerationError) : AdventureGenerationState
    data class Ready(
        val adventure: Adventure,
        /** Set while another adventure is being written; this one stays until that succeeds. */
        val regenerating: GenerationStage? = null,
        val regenerationError: AdventureGenerationError? = null,
    ) : AdventureGenerationState
}

/** What the player is waiting for. */
enum class GenerationStage { PLACES, STORY }

enum class AdventureGenerationError {
    UNAVAILABLE,
    NETWORK,
    TIMED_OUT,
    BUSY,
    QUOTA,
    INVALID_RESPONSE,
    BLOCKED,
    CITY_NOT_FOUND,
    CITY_NETWORK,
    CITY_UNAVAILABLE,
    LIMIT_REACHED,
    UNKNOWN,
}

sealed interface CitySearchState {
    data object Idle : CitySearchState
    data object Loading : CitySearchState
    data object Locating : CitySearchState
    data class Found(val cities: List<QuestCity>, val isPartial: Boolean = false) : CitySearchState
    data class Failed(val error: CitySearchError) : CitySearchState
}

enum class CitySearchError {
    NOT_FOUND,
    NETWORK,
    UNAVAILABLE,
    LOCATION_UNAVAILABLE,
    LOCATION_DENIED,
    LOCATION_NOT_FOUND,
}

class AdventureGenerationViewModel @JvmOverloads constructor(
    private val savedState: SavedStateHandle,
    private val billing: BillingRepository = AppServices.billing,
    private val quota: GenerationQuota = AppServices.quota,
    private val preferences: AppPreferences = AppServices.preferences,
    private val locator: DeviceLocator = AppServices.locator,
    private val quests: QuestRepository = AppServices.quests,
    private val placePhotos: PlacePhotoStore = AppServices.placePhotos,
) : ViewModel() {
    /** Options from the previous generation, used as the setup screen's starting values. */
    val savedSetup: SavedSetup? = preferences.lastSetup
    private val places = PhotonPlacesService()
    private val generator = FirebaseAdventureGenerator(
        places, StoryIdeas(load = { preferences.recentStoryIdeas }, save = { preferences.recentStoryIdeas = it }),
    )
    /** Stops of adventures the player was shown but may not have started, so they aren't in the journal. */
    private val offeredStops = mutableListOf<QuestPlace>()
    private val mutableState = MutableStateFlow<AdventureGenerationState>(AdventureGenerationState.Idle)
    val state = mutableState.asStateFlow()
    private var generationJob: Job? = null
    private var citySearchJob: Job? = null
    private var lastRequest: AdventureRequest? = null
    private val mutableCitySearchState = MutableStateFlow<CitySearchState>(CitySearchState.Idle)
    val citySearchState = mutableCitySearchState.asStateFlow()
    // On process recreation the setup restores its draft query. A previously confirmed city
    // must not overwrite that query or enable generation for a different location.
    private val mutableSelectedCity = MutableStateFlow(
        if (savedState.get<Boolean>(CITY_SELECTION_CLEARED) == true) null else preferences.lastCity,
    )
    val selectedCity = mutableSelectedCity.asStateFlow()
    private val mutableQuotaStatus = MutableStateFlow(quota.status(billing.premium.value))
    val quotaStatus = mutableQuotaStatus.asStateFlow()

    init {
        savedState.get<String>(PREVIEW)?.let { SavedAdventurePreview.decode(it) }?.let { restored ->
            lastRequest = restored.request
            mutableSelectedCity.value = restored.request.city
            mutableState.value = AdventureGenerationState.Ready(restored.adventure)
            offeredStops += restored.adventure.chapters.stops.distinctBy { it.id }
        }
        viewModelScope.launch { billing.premium.collect { refreshQuota() } }
    }

    fun refreshQuota() {
        mutableQuotaStatus.value = quota.status(billing.premium.value)
    }

    fun searchCities(query: String) {
        citySearchJob?.cancel()
        mutableCitySearchState.value = CitySearchState.Loading
        citySearchJob = viewModelScope.launch {
            try {
                val result = places.searchCityResults(query)
                ensureActive()
                mutableCitySearchState.value = if (result.cities.isEmpty()) {
                    CitySearchState.Failed(CitySearchError.NOT_FOUND)
                } else {
                    updateSelection(if (result.isPartial) null else QuestCity.obviousMatch(result.cities, query))
                    CitySearchState.Found(result.cities, isPartial = result.isPartial)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: PlaceLookupException) {
                ensureActive()
                mutableCitySearchState.value = CitySearchState.Failed(
                    when (error.reason) {
                        PlaceLookupError.NOT_FOUND -> CitySearchError.NOT_FOUND
                        PlaceLookupError.NETWORK -> CitySearchError.NETWORK
                        PlaceLookupError.UNAVAILABLE -> CitySearchError.UNAVAILABLE
                    },
                )
            } catch (_: Exception) {
                ensureActive()
                mutableCitySearchState.value = CitySearchState.Failed(CitySearchError.UNAVAILABLE)
            }
        }
    }

    fun selectCity(city: QuestCity) {
        val candidates = (mutableCitySearchState.value as? CitySearchState.Found)?.cities.orEmpty()
        if (city in candidates) updateSelection(city)
    }

    private fun updateSelection(city: QuestCity?) {
        mutableSelectedCity.value = city
        savedState[CITY_SELECTION_CLEARED] = city == null
        if (city != null) preferences.lastCity = city
        if (mutableState.value is AdventureGenerationState.Failed) {
            mutableState.value = AdventureGenerationState.Idle
        }
    }

    /**
     * Finds the settlement around the device's approximate position. The quest then searches for parks
     * around the player rather than around the settlement's centre, which matters in large cities.
     */
    fun useDeviceLocation() {
        citySearchJob?.cancel()
        mutableCitySearchState.value = CitySearchState.Locating
        citySearchJob = viewModelScope.launch {
            val position = try {
                locator.approximatePosition()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            ensureActive()
            if (position == null) {
                mutableCitySearchState.value = CitySearchState.Failed(CitySearchError.LOCATION_UNAVAILABLE)
                return@launch
            }
            try {
                val settlement = places.settlementAt(position.latitude, position.longitude)
                ensureActive()
                val city = settlement.copy(latitude = position.latitude, longitude = position.longitude)
                updateSelection(city)
                mutableCitySearchState.value = CitySearchState.Idle
            } catch (error: CancellationException) {
                throw error
            } catch (error: PlaceLookupException) {
                ensureActive()
                mutableCitySearchState.value = CitySearchState.Failed(
                    when (error.reason) {
                        PlaceLookupError.NOT_FOUND -> CitySearchError.LOCATION_NOT_FOUND
                        PlaceLookupError.NETWORK -> CitySearchError.NETWORK
                        PlaceLookupError.UNAVAILABLE -> CitySearchError.UNAVAILABLE
                    },
                )
            } catch (_: Exception) {
                ensureActive()
                mutableCitySearchState.value = CitySearchState.Failed(CitySearchError.UNAVAILABLE)
            }
        }
    }

    fun locationPermissionDenied() {
        citySearchJob?.cancel()
        mutableCitySearchState.value = CitySearchState.Failed(CitySearchError.LOCATION_DENIED)
    }

    fun clearCitySelection() {
        citySearchJob?.cancel()
        updateSelection(null)
        mutableCitySearchState.value = CitySearchState.Idle
    }

    fun generate(request: AdventureRequest) {
        if (generationJob?.isActive == true) return
        val previous = mutableState.value as? AdventureGenerationState.Ready
        fun reportFailure(error: AdventureGenerationError) {
            mutableState.value = previous?.copy(regenerating = null, regenerationError = error)
                ?: AdventureGenerationState.Failed(error)
        }
        refreshQuota()
        if (!mutableQuotaStatus.value.canGenerate) {
            reportFailure(AdventureGenerationError.LIMIT_REACHED)
            return
        }

        preferences.lastSetup = SavedSetup.from(request)
        lastRequest = request
        fun showStage(stage: GenerationStage) {
            mutableState.value = previous?.copy(regenerating = stage, regenerationError = null)
                ?: AdventureGenerationState.Loading(stage)
        }
        showStage(GenerationStage.PLACES)
        generationJob = viewModelScope.launch {
            try {
                val adventure = generator.generate(
                    request,
                    earlierStops = earlierStops() + offeredStops,
                    onWriting = {
                        ensureActive()
                        showStage(GenerationStage.STORY)
                    },
                )
                ensureActive()
                offeredStops += adventure.chapters.stops.distinctBy { it.id }
                savedState[PREVIEW] = SavedAdventurePreview(adventure, request).encode()
                quota.recordGeneration()
                refreshQuota()
                mutableState.value = AdventureGenerationState.Ready(adventure)
                // The walk may lead to where there is no internet.
                viewModelScope.launch { placePhotos.prepare(adventure.chapters.stops.mapNotNull { it.photo }) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                ensureActive()
                val failure = error.toGenerationError()
                Log.w("AdventureGeneration", "Generation failed: ${failure.name} (${error.javaClass.simpleName})")
                reportFailure(failure)
            }
        }
    }

    /** New places are a bonus: a journal that can't be read must not stop a new adventure. */
    private suspend fun earlierStops(): List<QuestPlace> = try {
        quests.earlierStops()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Log.w("AdventureGeneration", "Could not read earlier stops (${error.javaClass.simpleName})")
        emptyList()
    }

    /** True once a setup was submitted, so the preview can ask for another adventure from it. */
    val canGenerateAnother: Boolean get() = lastRequest != null

    fun generateAnother() {
        if (mutableState.value is AdventureGenerationState.Ready) lastRequest?.let(::generate)
    }

    /** Back to the setup, or to the adventure that was about to be replaced. Nothing is counted against the limit. */
    fun cancelGeneration() {
        mutableState.value = when (val current = mutableState.value) {
            is AdventureGenerationState.Loading -> AdventureGenerationState.Idle
            is AdventureGenerationState.Ready -> if (current.regenerating == null) return else current.copy(regenerating = null)
            else -> return
        }
        generationJob?.cancel()
        generationJob = null
    }

    fun reset() {
        generationJob?.cancel()
        generationJob = null
        lastRequest = null
        savedState.remove<String>(PREVIEW)
        citySearchJob?.cancel()
        if (mutableCitySearchState.value == CitySearchState.Loading ||
            mutableCitySearchState.value == CitySearchState.Locating
        ) {
            mutableCitySearchState.value = CitySearchState.Idle
        }
        mutableState.value = AdventureGenerationState.Idle
    }

    private companion object {
        const val PREVIEW = "adventurePreview.v1"
        const val CITY_SELECTION_CLEARED = "citySelectionCleared"
    }
}

private fun Exception.toGenerationError(): AdventureGenerationError = if (isBlockedBySafetyFilter()) {
    AdventureGenerationError.BLOCKED
} else when (this) {
    is PlaceLookupException -> when (reason) {
        PlaceLookupError.NOT_FOUND -> AdventureGenerationError.CITY_NOT_FOUND
        PlaceLookupError.NETWORK -> AdventureGenerationError.CITY_NETWORK
        PlaceLookupError.UNAVAILABLE -> AdventureGenerationError.CITY_UNAVAILABLE
    }
    is AdventureAiUnavailableException,
    is APINotConfiguredException,
    is InvalidAPIKeyException,
    is PermissionMissingException,
    is ServiceDisabledException,
    is UnsupportedUserLocationException -> AdventureGenerationError.UNAVAILABLE

    is QuotaExceededException -> AdventureGenerationError.QUOTA

    is InvalidAdventureResponseException,
    is ContentBlockedException,
    is PromptBlockedException,
    is ResponseStoppedException,
    is SerializationException -> AdventureGenerationError.INVALID_RESPONSE

    else -> when {
        isAdventureGenerationTimeout() -> AdventureGenerationError.TIMED_OUT
        isAdventureServiceBusy() -> AdventureGenerationError.BUSY
        generateSequence<Throwable>(this) { it.cause }.take(8).any { it is IOException } ->
            AdventureGenerationError.NETWORK
        else -> AdventureGenerationError.UNKNOWN
    }
}
