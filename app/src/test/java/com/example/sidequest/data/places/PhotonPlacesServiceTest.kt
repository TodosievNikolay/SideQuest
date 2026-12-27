package com.example.sidequest.data.places

import com.example.sidequest.domain.adventure.InterestKind
import com.example.sidequest.domain.adventure.QuestCity
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.isForDaylightOnly
import com.example.sidequest.domain.adventure.isSamePlaceAs
import com.example.sidequest.domain.adventure.isSettlementArea
import com.example.sidequest.domain.adventure.isSight
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotonPlacesServiceTest {
    private val village = QuestCity(
        id = "node:31529076",
        name = "Żarnowiec",
        region = "Pomeranian Voivodeship",
        country = "Poland",
        latitude = 54.7887218,
        longitude = 18.0812105,
        sourceUrl = "https://www.openstreetmap.org/node/31529076",
    )

    @Test
    fun searchesSmallSettlementsEvenWhenFuzzyCityResultsExist() = runBlocking {
        val requests = mutableListOf<List<Pair<String, String>>>()
        val service = PhotonPlacesService { path, parameters ->
            assertEquals("api/", path)
            requests += parameters
            if (parameters.contains("osm_tag" to "place:city")) {
                collection(settlement(1, "Unrelated City", "city", "United States"))
            } else {
                collection(settlement(2, "Y", "village", "France"))
            }
        }

        val cities = service.searchCities(" Y ")

        assertEquals(listOf("Unrelated City", "Y"), cities.map { it.name })
        assertEquals(2, requests.size)
        assertTrue(requests.all { it.contains("q" to "Y") && it.contains("limit" to "5") })
        assertEquals(
            listOf("place:town", "place:village", "place:hamlet", "place:municipality"),
            requests[1].filter { it.first == "osm_tag" }.map { it.second },
        )
    }

    @Test
    fun interleavesBothGroupsAndKeepsUkrainianOdesaAlongsideNamesakeVillages() = runBlocking {
        val service = PhotonPlacesService { _, parameters ->
            if (parameters.contains("osm_tag" to "place:city")) {
                collection(
                    settlement(1, "Odessa", "city", "United States"),
                    settlement(2, "Odesa", "city", "Ukraine"),
                )
            } else {
                collection(
                    settlement(3, "Odessa", "village", "United States", latitude = 48.3),
                    settlement(4, "Odessa", "village", "Canada"),
                    settlement(1, "Odessa", "city", "United States"),
                )
            }
        }

        val cities = service.searchCities("Odessa")

        assertEquals(listOf("node:1", "node:3", "node:2", "node:4"), cities.map { it.id })
        assertEquals("Ukraine", cities[2].country)
    }

    @Test
    fun keepsBothGroupsBoundedAndDeduplicatesByActualSource() = runBlocking {
        val service = PhotonPlacesService { _, parameters ->
            val cityGroup = parameters.contains("osm_tag" to "place:city")
            val start = if (cityGroup) 1 else 11
            collection(*(start..start + 7).map {
                settlement(it.toLong(), "Settlement $it", if (cityGroup) "city" else "town", "Poland")
            }.toTypedArray())
        }

        val cities = service.searchCities("Settlement")

        assertEquals(10, cities.size)
        assertEquals(listOf(1L, 11L, 2L, 12L, 3L, 13L, 4L, 14L, 5L, 15L), cities.map {
            it.id.substringAfter(':').toLong()
        })
    }

    @Test
    fun keepsVerifiedCityMatchesWhenTheSettlementRequestFails() = runBlocking {
        val service = PhotonPlacesService { _, parameters ->
            if (parameters.contains("osm_tag" to "place:city")) {
                collection(settlement(1, "Odesa", "city", "Ukraine"))
            } else {
                throw PlaceLookupException(PlaceLookupError.NETWORK)
            }
        }

        val result = service.searchCityResults("Odesa")

        assertEquals(listOf("node:1"), result.cities.map { it.id })
        assertEquals("Ukraine", result.cities.single().country)
        assertTrue(result.isPartial)
    }

    @Test
    fun stillFindsAVillageAfterTheCityRequestFails() = runBlocking {
        var requests = 0
        val service = PhotonPlacesService { _, parameters ->
            requests++
            if (parameters.contains("osm_tag" to "place:city")) {
                throw PlaceLookupException(PlaceLookupError.UNAVAILABLE)
            } else {
                collection(settlement(2, "Y", "village", "France"))
            }
        }

        val result = service.searchCityResults("Y")

        assertEquals(2, requests)
        assertEquals(listOf("Y"), result.cities.map { it.name })
        assertTrue(result.isPartial)
    }

    @Test
    fun preservesTheFirstLookupFailureWhenBothGroupsFail() {
        val firstFailure = PlaceLookupException(PlaceLookupError.NETWORK)
        var requests = 0
        val service = PhotonPlacesService { path, _ ->
            if (!path.startsWith("nominatim/")) requests++
            throw if (requests == 1) firstFailure else PlaceLookupException(PlaceLookupError.UNAVAILABLE)
        }

        val caught = assertThrows(PlaceLookupException::class.java) {
            runBlocking { service.searchCities("Odesa") }
        }

        assertSame(firstFailure, caught)
        assertEquals(2, requests)
    }

    @Test
    fun anEmptySuccessfulGroupDoesNotHideTheOtherGroupsFailure() {
        for (failingRequest in 1..2) {
            val failure = PlaceLookupException(PlaceLookupError.NETWORK)
            var requests = 0
            val service = PhotonPlacesService { path, _ ->
                if (path.startsWith("nominatim/")) throw PlaceLookupException(PlaceLookupError.UNAVAILABLE)
                requests++
                if (requests == failingRequest) throw failure
                collection()
            }

            val caught = assertThrows(PlaceLookupException::class.java) {
                runBlocking { service.searchCityResults("Odesa") }
            }

            assertSame(failure, caught)
            assertEquals(2, requests)
        }
    }

    @Test
    fun retriesPartialResultsAndCachesOnlyTheRecoveredCompleteResponse() = runBlocking {
        var requests = 0
        val service = PhotonPlacesService { _, parameters ->
            requests++
            if (parameters.contains("osm_tag" to "place:city")) {
                collection(settlement(1, "Odesa", "city", "Ukraine"))
            } else if (requests == 2) {
                throw PlaceLookupException(PlaceLookupError.NETWORK)
            } else {
                collection(settlement(2, "Odessa", "village", "Canada"))
            }
        }

        val partial = service.searchCityResults(" Odesa ")
        val recovered = service.searchCityResults("Odesa")
        val cached = service.searchCityResults("odesa")

        assertTrue(partial.isPartial)
        assertEquals(listOf("node:1"), partial.cities.map { it.id })
        assertFalse(recovered.isPartial)
        assertEquals(listOf("node:1", "node:2"), recovered.cities.map { it.id })
        assertEquals(recovered, cached)
        assertEquals(4, requests)
    }

    @Test
    fun cancellationOfEitherGroupNeverReturnsPartialResults() {
        for (cancelledRequest in 1..2) {
            val cancellation = CancellationException("Cancelled search")
            var requests = 0
            val service = PhotonPlacesService { _, _ ->
                requests++
                if (requests == cancelledRequest) throw cancellation
                collection(settlement(1, "Odesa", "city", "Ukraine"))
            }

            val caught = assertThrows(CancellationException::class.java) {
                runBlocking { service.searchCityResults("Odesa") }
            }

            assertSame(cancellation, caught)
            assertEquals(cancelledRequest, requests)
        }
    }

    @Test
    fun twoEmptySuccessfulGroupsRemainNotFound() {
        var requests = 0
        val service = PhotonPlacesService { path, _ ->
            requests++
            if (path.startsWith("nominatim/")) "[]" else collection()
        }

        val caught = assertThrows(PlaceLookupException::class.java) {
            runBlocking { service.searchCities("Missing settlement") }
        }

        assertEquals(PlaceLookupError.NOT_FOUND, caught.reason)
        assertEquals(3, requests)
    }

    @Test
    fun asksNominatimWhenPhotonFindsNothing() = runBlocking {
        val service = PhotonPlacesService { path, _ ->
            if (path.startsWith("nominatim/")) "[${nominatimSettlement(1553098, "Gdańsk", "city")}]" else collection()
        }

        assertEquals(listOf("Gdańsk"), service.searchCities("Danzig").map { it.name })
    }

    @Test
    fun aCyrillicNameIsSearchedInNominatimFirst() = runBlocking {
        for (language in MapLanguage.entries) {
            val paths = mutableListOf<String>()
            val service = PhotonPlacesService({ language }) { path, parameters ->
                paths += path
                assertTrue(parameters.contains("accept-language" to language.nominatim))
                "[${nominatimSettlement(1553098, "Гданьск", "city")}]"
            }

            val city = service.searchCities("Гданьск").single()

            assertEquals(listOf("nominatim/search"), paths)
            assertEquals("PL", city.countryCode)
        }
    }

    @Test
    fun aMisspelledCyrillicNameStillReachesPhoton() = runBlocking {
        val service = PhotonPlacesService({ MapLanguage.RUSSIAN }) { path, _ ->
            if (path.startsWith("nominatim/")) "[]" else collection(settlement(1, "Moscow", "city", "Russia"))
        }

        assertEquals(listOf("Moscow"), service.searchCities("Масква").map { it.name })
    }

    @Test
    fun aFailedNominatimSearchIsNotReportedAsAMissingCity() {
        val service = PhotonPlacesService({ MapLanguage.RUSSIAN }) { path, _ ->
            if (path.startsWith("nominatim/")) throw PlaceLookupException(PlaceLookupError.NETWORK) else collection()
        }

        val caught = assertThrows(PlaceLookupException::class.java) {
            runBlocking { service.searchCities("Прага") }
        }

        assertEquals(PlaceLookupError.NETWORK, caught.reason)
    }

    @Test
    fun switchingTheLanguageDoesNotReuseNamesFromTheOtherOne() = runBlocking {
        var language = MapLanguage.ENGLISH
        val service = PhotonPlacesService({ language }) { path, _ ->
            if (path.startsWith("nominatim/")) "[${nominatimSettlement(1, "Гданьск", "city")}]"
            else collection(settlement(1, "Gdansk", "city", "Poland"))
        }

        assertEquals("Gdansk", service.searchCities("Gdansk").single().name)
        language = MapLanguage.RUSSIAN
        assertEquals("Гданьск", service.searchCities("Gdansk").single().name)
    }

    @Test
    fun aSettlementMappedTwiceIsOfferedOnce() = runBlocking {
        val service = PhotonPlacesService { _, parameters ->
            if (parameters.contains("osm_tag" to "place:city")) {
                collection(settlement(1, "Kurchatov", "city", "Kazakhstan"), settlement(2, "Kurchatov", "city", "Kazakhstan"))
            } else {
                collection(settlement(3, "Kurchatov", "village", "Kazakhstan", latitude = 44.0))
            }
        }

        assertEquals(listOf("node:1", "node:3"), service.searchCities("Kurchatov").map { it.id })
    }

    @Test
    fun emptyValidPoiResponseUsesOnlyTheSelectedMappedSettlement() = runBlocking {
        val service = PhotonPlacesService { path, _ ->
            assertEquals("reverse/", path)
            collection()
        }

        val places = service.chapterPlaces(village, 60)
        val expected = QuestPlace(
            id = village.id,
            name = village.name,
            category = QuestPlace.SETTLEMENT_AREA_CATEGORY,
            latitude = village.latitude,
            longitude = village.longitude,
            sourceUrl = village.sourceUrl,
        )

        assertEquals(List(3) { expected }, places)
        assertTrue(places.all { it.isSettlementArea })
    }

    @Test
    fun keepsNearbyMappedPoiInsteadOfFallingBack() = runBlocking {
        val service = PhotonPlacesService { _, _ ->
            collection(
                """{
                    "properties":{"osm_type":"N","osm_id":99,"name":"Village Square",
                        "osm_key":"place","osm_value":"square","country":"Poland"},
                    "geometry":{"type":"Point","coordinates":[18.082,54.789]}
                }""",
            )
        }

        val places = service.chapterPlaces(village, 60)

        assertEquals(3, places.size)
        assertTrue(places.all { it.id == "node:99" && it.category == "Square" })
    }

    @Test
    fun usesTheShortestOrderFromTheSearchPointWithoutAnUnnecessaryReturnTrip() {
        fun stop(id: Int) = QuestPlace(
            id = "node:$id", name = "Square $id", category = "Square",
            latitude = village.latitude + id * 0.001, longitude = village.longitude,
            sourceUrl = "https://www.openstreetmap.org/node/$id",
        )
        val (near, middle, far) = listOf(stop(1), stop(2), stop(3))
        assertEquals(listOf(near, middle, far), chapterOrder(village, listOf(far, near, middle)))
        assertEquals(listOf(near, far, far), chapterOrder(village, listOf(far, near)))
        assertEquals(listOf(near, near, near), chapterOrder(village, listOf(near)))
    }

    @Test
    fun picksThreeDistinctPlacesAndVariesThemBetweenAdventures() = runBlocking {
        var requests = 0
        val service = PhotonPlacesService { _, _ ->
            requests++
            collection(
                *(1..6).map { id ->
                    """{
                        "properties":{"osm_type":"N","osm_id":$id,"name":"Square $id",
                            "osm_key":"place","osm_value":"square","country":"Poland"},
                        "geometry":{"type":"Point","coordinates":[18.082,54.789]}
                    }"""
                }.toTypedArray(),
            )
        }

        val picks = (1..20).map { service.chapterPlaces(village, 60) }

        assertTrue(picks.all { trio -> trio.map { it.id }.toSet().size == 3 })
        assertTrue(picks.map { trio -> trio.map { it.id } }.toSet().size > 1)
        // One for parks and squares and one for sights; the other nineteen adventures use the saved answer.
        assertEquals(2, requests)
    }

    @Test
    fun squaresWithTheSameNameCountAsOnePlace() = runBlocking {
        val service = PhotonPlacesService { _, _ ->
            collection(square(1, "Red Square"), square(2, "red square"), square(3, "Theatre Square"))
        }

        repeat(10) {
            val names = service.chapterPlaces(village, 60).map { it.name }.toSet()
            assertEquals(setOf("Red Square", "Theatre Square"), names)
        }
    }

    @Test
    fun placeNamesAreRussianWhereStreetsAreSignedInCyrillic() = runBlocking {
        for ((countryCode, expected) in listOf("RU" to "default", "GE" to "en", "" to "en")) {
            var requested: String? = null
            val service = PhotonPlacesService({ MapLanguage.RUSSIAN }) { _, parameters ->
                requested = parameters.first { it.first == "lang" }.second
                collection(square(1, "Square"))
            }

            service.chapterPlaces(village.copy(countryCode = countryCode), 60)

            assertEquals(expected, requested)
        }
    }

    @Test
    fun placesAcrossTheBorderAreRecognisedByCountryCodeInAnyLanguage() = runBlocking {
        val service = PhotonPlacesService({ MapLanguage.RUSSIAN }) { _, _ ->
            collection(
                square(1, "Home", country = "Polska", countryCode = "PL"),
                square(2, "Abroad", country = "Polska", countryCode = "DE"),
            )
        }

        val places = service.chapterPlaces(village.copy(country = "Польша", countryCode = "PL"), 60)

        assertEquals(setOf("Home"), places.map { it.name }.toSet())
    }

    @Test
    fun aStopIsNeverSwappedForOneAcrossTheBorder() = runBlocking {
        // Narva and Ivangorod: the closest free square is on the other bank, in another country.
        val service = PhotonPlacesService { _, _ ->
            collection(
                square(1, "Blocked", countryCode = "EE"),
                square(2, "Abroad", latitude = village.latitude + 0.002, countryCode = "RU"),
                square(3, "Home", latitude = village.latitude + 0.006, countryCode = "EE"),
            )
        }
        val blocked = stop(1, village.latitude)

        assertEquals("Home", service.replacementPlace(blocked, null, 60, listOf(blocked), emptySet())?.name)
    }

    @Test
    fun sightsAreFoundInTheirOwnSearchSoTheyNeverCrowdOutParks() = runBlocking {
        val searches = mutableListOf<List<String>>()
        val service = PhotonPlacesService { _, parameters ->
            val tags = parameters.filter { it.first == "osm_tag" }.map { it.second }
            searches += tags
            if ("tourism:artwork" in tags) {
                collection(
                    place(3, "Cat with a Tablet", "tourism", "artwork"), place(4, "Old Bastion", "tourism", "viewpoint"),
                    // The same fountain mapped twice, and something this search never asked for.
                    place(5, "lion fountain", "tourism", "artwork"), place(6, "Wax Museum", "tourism", "museum"),
                    place(7, "Royal Castle", "historic", "castle"), place(8, "River Gate", "historic", "city_gate"),
                )
            } else {
                collection(place(2, "Lion Fountain", "amenity", "fountain"))
            }
        }

        val found = (1..40).flatMap { service.chapterPlaces(village, 60) }.associate { it.name to it.category }

        assertEquals(
            mapOf(
                "Cat with a Tablet" to "Artwork", "Old Bastion" to "Viewpoint", "Lion Fountain" to "Fountain",
                "Royal Castle" to "Castle", "River Gate" to "City gate",
            ),
            found,
        )
        assertEquals(
            listOf(
                listOf("leisure:park", "place:square", "amenity:fountain"),
                listOf("tourism:artwork", "tourism:viewpoint", "historic:castle", "historic:city_gate"),
            ),
            searches,
        )
    }

    @Test
    fun aFailedSearchForSightsKeepsTheParks() = runBlocking {
        var nominatimRequests = 0
        val service = PhotonPlacesService { path, parameters ->
            if (path != "reverse/") nominatimRequests++
            if (path != "reverse/" || "osm_tag" to "tourism:artwork" in parameters) {
                throw PlaceLookupException(PlaceLookupError.NETWORK)
            }
            collection(square(1, "Red Square"), square(2, "Theatre Square"))
        }

        assertEquals(setOf("node:1", "node:2"), service.chapterPlaces(village, 60).map { it.id }.toSet())
        assertEquals(0, nominatimRequests)
    }

    @Test
    fun aRouteHasOneSightAtMostAndKeepsItsStopsApart() {
        fun latitude(step: Int) = village.latitude + step * 0.0015
        val squares = listOf(stop(1, latitude(0)), stop(2, latitude(1)), stop(3, latitude(1) + 0.0001))
        val sights = (4..8).map { stop(it, latitude(it - 2)).copy(category = QuestPlace.ARTWORK_CATEGORY) }
        repeat(50) { seed ->
            val stops = pickStops(village, squares + sights, 90, Random(seed))
            assertEquals(3, stops.size)
            assertEquals(1, stops.count { it.isSight })
            assertFalse("Two stops side by side: ${stops.map { it.id }}", stops.containsAll(squares.drop(1)))
        }
        // An old town with nothing but sculptures still gets three stops.
        assertEquals(3, pickStops(village, sights, 90).size)
        // Three sculptures around one fountain are a single stop; the one down the street makes it a walk.
        val cluster = (0..2).map { sights.first().copy(id = "node:${20 + it}", latitude = village.latitude + it * 0.0002) }
        repeat(20) { seed ->
            val stops = pickStops(village, cluster + sights.last(), 90, Random(seed))
            assertEquals(2, stops.size)
            assertTrue(sights.last() in stops)
        }
        // With nothing further away, neighbours are still better than one place for the whole story.
        assertEquals(3, pickStops(village, cluster, 90).size)
        // With time for one stop only, it is a place to walk around.
        val far = sights.first().copy(latitude = village.latitude + 0.05)
        repeat(20) { seed -> assertEquals(squares.first(), pickStops(village, listOf(squares.first(), far), 30, Random(seed)).single()) }
    }

    @Test
    fun anotherAdventureGoesToPlacesThePlayerHasNotSeen() {
        val places = (1..9).map { stop(it, village.latitude + it * 0.0015) }
        repeat(20) { seed ->
            val random = Random(seed)
            val earlier = mutableListOf<QuestPlace>()
            fun walk() = pickStops(village, places, 90, random, earlierStops = earlier).also { earlier += it }
            // Every place comes up before any of them does again, and then they take turns.
            repeat(3) { walk() }
            assertEquals(places.toSet(), earlier.toSet())
            repeat(3) { walk() }
            assertEquals(List(9) { 2 }, places.map { place -> earlier.count { it == place } })
        }
        // One square is often mapped as several objects, so another ID doesn't make it new.
        val seen = places.take(6).map { it.copy(id = "way:${it.id}", longitude = it.longitude + 0.0005) }
        assertEquals(places.drop(6).toSet(), pickStops(village, places, 90, earlierStops = seen).toSet())
        // A far namesake is a different place.
        assertFalse(places.first().isSamePlaceAs(places.first().copy(id = "way:1", latitude = village.latitude + 0.1)))
        // After dark an unknown park is still no reason to leave the lit squares.
        val parks = (10..12).map { stop(it, village.latitude + it * 0.0015).copy(category = QuestPlace.PARK_CATEGORY) }
        assertTrue(pickStops(village, places + parks, 90, dark = true, earlierStops = places).none { it in parks })
    }

    @Test
    fun placesWithSomethingToTellComeFirstUntilThePlayerHasSeenThem() {
        val places = (1..9).map { stop(it, village.latitude + it * 0.0015) }
        val notable = mapOf("node:2" to 1, "node:5" to 2, "node:8" to 1)
        repeat(20) { seed ->
            val first = pickStops(village, places, 90, Random(seed), notable = notable)
            assertEquals(notable.keys, first.map { it.id }.toSet())
            val second = pickStops(village, places, 90, Random(seed), earlierStops = first, notable = notable)
            assertTrue(second.none { it.id in notable })
        }
        // An article is worth more than a year.
        val threeOfFour = notable + ("node:9" to 2)
        repeat(20) { seed -> assertTrue(pickStops(village, places, 90, Random(seed), notable = threeOfFour).map { it.id }.containsAll(listOf("node:5", "node:9"))) }
        // They are no reason for a longer walk or for a dark park.
        val far = stop(10, village.latitude + 0.05)
        assertFalse(far in pickStops(village, places + far, 90, notable = mapOf(far.id to 2)))
        val park = stop(11, village.latitude + 0.001).copy(category = QuestPlace.PARK_CATEGORY)
        assertFalse(park in pickStops(village, places + park, 90, dark = true, notable = mapOf(park.id to 2)))
    }

    @Test
    fun aClosedPlaceIsNoStop() = runBlocking {
        val service = PhotonPlacesService { _, _ -> collection(square(1, "Yard", latitude = village.latitude), square(2, "Main Square")) }
        val beach = beach(5, 0.0)
        val asked = mutableListOf<List<String>>()
        suspend fun stops(vararg closed: String, wanted: List<QuestPlace> = emptyList()) = service.chapterPlaces(village, 60, wanted = wanted) { places ->
            asked += places.map { it.id }
            PlaceSurvey(unsuitable = closed.toSet())
        }.map { it.name }.toSet()

        assertEquals(setOf("Main Square"), stops("node:1"))
        assertEquals(setOf("Yard", "Main Square"), stops(beach.id, wanted = listOf(beach)))
        assertEquals(listOf(listOf("node:1", "node:2"), listOf(beach.id, "node:1", "node:2")), asked)
        // With nowhere else to go, the player chooses a spot near the middle of the map.
        assertEquals(QuestPlace.SETTLEMENT_AREA_CATEGORY, service.chapterPlaces(village, 60) { PlaceSurvey(unsuitable = setOf("node:1", "node:2")) }.first().category)
    }

    @Test
    fun theFirstAdventureStartsNearby() {
        val places = (1..9).map { stop(it, village.latitude + it * 0.0015) }
        repeat(50) { seed ->
            val first = chapterOrder(village, pickStops(village, places, 30, Random(seed))).first()
            assertTrue("Starts at ${first.id}", first in places.take(4))
        }
    }

    @Test
    fun afterDarkSquaresComeBeforeParks() {
        val parks = (1..3).map { stop(it, village.latitude + it * 0.0015).copy(category = QuestPlace.PARK_CATEGORY) }
        val squares = (4..5).map { stop(it, village.latitude + it * 0.0015) }
        val thirdSquare = stop(6, village.latitude + 6 * 0.0015)
        repeat(30) { seed ->
            fun stops(nearby: List<QuestPlace>) = pickStops(village, nearby, 90, Random(seed), dark = true)
            assertEquals((squares + thirdSquare).toSet(), stops(parks + squares + thirdSquare).toSet())
            // With two squares the walk still has three stops, and only one of them is a park.
            assertEquals(squares.toSet(), stops(parks + squares).filterNot { it in parks }.toSet())
            assertEquals(1, stops(parks + squares).count { it in parks })
            assertEquals(3, stops(parks).size)
        }
        // A hill with a view is for daylight, even when that leaves two stops or none to swap for.
        assertTrue(stop(7, 0.0).copy(category = QuestPlace.CASTLE_CATEGORY).isForDaylightOnly)
        val hill = stop(7, village.latitude + 7 * 0.0015).copy(category = QuestPlace.VIEWPOINT_CATEGORY)
        assertEquals(3, pickStops(village, squares + hill, 90).size)
        assertEquals(squares.toSet(), pickStops(village, squares + hill, 90, dark = true).toSet())
        assertEquals(hill, pickReplacement(squares[0], null, listOf(hill), squares, emptySet()))
        assertNull(pickReplacement(squares[0], null, listOf(hill), squares, emptySet(), dark = true))
        // With time for a single stop it is the lit one.
        val farPark = parks.first().copy(latitude = village.latitude + 0.05)
        repeat(20) { seed ->
            assertEquals(squares.take(1), pickStops(village, listOf(farPark, squares.first()), 30, Random(seed), dark = true))
        }

        fun replacement(dark: Boolean, nearby: List<QuestPlace> = parks + squares) =
            pickReplacement(parks.first(), null, nearby, listOf(parks.first()), emptySet(), dark)
        assertEquals(parks[1], replacement(dark = false))
        assertEquals(squares[0], replacement(dark = true))
        assertEquals(parks[1], replacement(dark = true, nearby = parks))
    }

    @Test
    fun aSightReplacesAStopOnlyWhenNothingElseIsLeftAndItStandsApart() {
        val blocked = stop(1, village.latitude)
        val inside = stop(2, village.latitude + 0.0003).copy(category = QuestPlace.ARTWORK_CATEGORY)
        val outside = stop(3, village.latitude + 0.002).copy(category = QuestPlace.ARTWORK_CATEGORY)
        val square = stop(4, village.latitude + 0.006)
        fun replacement(vararg nearby: QuestPlace) =
            pickReplacement(blocked, null, nearby.toList(), listOf(blocked), emptySet())

        assertEquals(square, replacement(inside, outside, square))
        assertEquals(outside, replacement(inside, outside))
        assertNull(replacement(inside))
    }

    @Test
    fun placesForTheInterestsAreWorthGoingToTheOtherEndOfTheCity() = runBlocking {
        val beach = beach(1, 0.08)
        val pier = beach(2, 0.084).copy(name = "Molo", category = "Pier")
        val service = PhotonPlacesService { _, parameters ->
            // Whatever ordinary stops there are, they are looked for around the beach.
            assertTrue(parameters.toMap().getValue("lat").toDouble() in beach.latitude..pier.latitude)
            collection(square(3, "Beach Square", latitude = village.latitude + 0.082))
        }

        repeat(10) {
            val stops = service.chapterPlaces(village, 60, wanted = listOf(beach, pier))
            assertEquals(setOf("Plaża 1", "Molo", "Beach Square"), stops.map { it.name }.toSet())
            // The walk still starts at the end that is closer to the centre.
            assertEquals(beach, stops.first())
        }
    }

    @Test
    fun aFailedSearchAroundTheInterestsKeepsThem() = runBlocking {
        val offline = PhotonPlacesService { _, _ -> throw PlaceLookupException(PlaceLookupError.NETWORK) }
        assertEquals(List(3) { beach(1, 0.08) }, offline.chapterPlaces(village, 60, wanted = listOf(beach(1, 0.08))))
        assertThrows(PlaceLookupException::class.java) { runBlocking { offline.chapterPlaces(village, 60) } }
        // In a village where nothing else is mapped, the beach beats the middle of the map.
        val empty = PhotonPlacesService { _, _ -> collection() }
        assertEquals(List(3) { beach(1, 0.0) }, empty.chapterPlaces(village, 60, wanted = listOf(beach(1, 0.0))))
    }

    @Test
    fun placesForDaylightAreNoReasonToGoSomewhereInTheDark() = runBlocking {
        val service = PhotonPlacesService { _, _ -> collection(square(3, "Main Square")) }
        val cape = beach(1, 0.08).copy(category = InterestKind.CAPE.category)

        assertTrue(cape in service.chapterPlaces(village, 60, wanted = listOf(cape)))
        assertEquals(setOf("Main Square"), service.chapterPlaces(village, 60, dark = true, wanted = listOf(cape)).map { it.name }.toSet())
    }

    @Test
    fun everyRouteAnswersTheInterestsAsOftenAsItCan() {
        val squares = (1..6).map { stop(it, village.latitude + it * 0.0015) }
        val beaches = listOf(beach(11, 0.002), beach(12, 0.004))
        val pier = beach(13, 0.006).copy(category = "Pier")
        repeat(30) { seed ->
            fun stops(wanted: List<QuestPlace>, earlier: List<QuestPlace> = emptyList(), dark: Boolean = false) =
                pickStops(village, squares, 90, Random(seed), dark, earlier, wanted).also { assertEquals(3, it.size) }
            assertTrue(beaches.first() in stops(beaches.take(1)))
            assertEquals((beaches + pier).toSet(), stops(beaches + pier, dark = true).toSet())
            // Two kinds of places are better than two of the same.
            assertTrue(pier in stops(beaches + beach(14, 0.005) + pier))
            // Only what was already visited gives way to new places.
            assertTrue(beaches.first() in stops(beaches.take(1), earlier = beaches))
        }
        // Two beaches at the two ends of a walk with nothing between them beat one beach with squares around it.
        val ends = listOf(beach(16, 0.012), beach(17, 0.0255))
        repeat(10) { seed ->
            assertEquals(ends.toSet(), pickStops(village, squares, 60, Random(seed), wanted = ends).toSet())
        }
        // The only thing that fits a short walk is still the one the player asked for.
        assertEquals(beach(15, 0.05), pickStops(village, squares.take(1), 30, wanted = listOf(beach(15, 0.05))).single())
    }

    @Test
    fun theInterestAreaIsNearAndHasCompany() {
        val near = listOf(beach(1, 0.020), beach(2, 0.022))
        val far = listOf(beach(3, 0.090), beach(4, 0.092))
        repeat(20) { seed ->
            fun area(earlier: List<QuestPlace> = emptyList(), vararg wanted: QuestPlace) =
                interestArea(village, wanted.toList(), 60, earlier, Random(seed)).toSet()
            assertEquals(near.toSet(), area(wanted = (near + far).toTypedArray()))
            // A place on its own at the same distance loses to two within one walk.
            val lonely = beach(5, -0.021)
            assertEquals(near.toSet(), area(wanted = arrayOf(near[0], near[1], lonely)))
            // After several walks at the near beaches it is time for the others.
            assertEquals(far.toSet(), area(near + near + near + near, *(near + far).toTypedArray()))
        }
        assertEquals(emptyList<QuestPlace>(), interestArea(village, emptyList(), 60))
    }

    @Test
    fun interestsAreSearchedFarAndCrowdedKindsOnTheirOwn() = runBlocking {
        val searches = mutableListOf<Pair<String, Map<String, List<String>>>>()
        val service = PhotonPlacesService { path, parameters ->
            val values = parameters.groupBy({ it.first }, { it.second })
            searches += path to values
            val tags = values.getValue("osm_tag")
            when {
                path == "api/" -> collection(place(1, "Smok Wawelski", "tourism", "artwork"), place(2, "Hotel Smok", "tourism", "hotel"))
                "man_made:pier" in tags -> collection(
                    place(3, "Molo", "man_made", "pier"), place(4, "Ujuvkai nr 4", "man_made", "pier"),
                )
                else -> collection(
                    place(5, "Plaża miejska", "natural", "beach"), place(6, "Plaża nudystów", "natural", "beach"),
                    place(1, "Smok Wawelski", "tourism", "artwork"),
                )
            }
        }
        suspend fun search() = service.interestPlaces(
            village, listOf(InterestKind.BEACH, InterestKind.PIER, InterestKind.LIGHTHOUSE), listOf("Smok"),
        )

        assertEquals(listOf("Smok Wawelski", "Plaża miejska", "Molo"), search().map { it.name })
        assertEquals(listOf("Artwork", "Beach", "Pier"), search().map { it.category })

        // The second answer came from memory.
        assertEquals(listOf("api/", "reverse/", "reverse/"), searches.map { it.first })
        assertEquals(listOf("Smok"), searches[0].second["q"])
        assertEquals(listOf("natural:beach", "man_made:lighthouse"), searches[1].second["osm_tag"])
        assertEquals(listOf("man_made:pier"), searches[2].second["osm_tag"])
        assertEquals(listOf("12.0"), searches[1].second["radius"])
    }

    @Test
    fun aCafeCalledLionDoesNotHideTheLion() = runBlocking {
        val service = PhotonPlacesService { _, _ ->
            collection(
                place(1, "Лев", "amenity", "cafe"), place(2, "Лев", "tourism", "artwork"),
                place(3, "лев", "tourism", "artwork"),
            )
        }
        val found = service.interestPlaces(village, listOf(InterestKind.CAFE, InterestKind.ARTWORK), listOf("лев"))
        assertEquals(listOf("node:1", "node:2"), found.map { it.id })
    }

    @Test
    fun afterOneFailureNobodyWaitsForTheOtherSearches() = runBlocking {
        var requests = 0
        val offline = PhotonPlacesService { _, _ ->
            requests++
            throw PlaceLookupException(PlaceLookupError.NETWORK)
        }
        val kinds = listOf(InterestKind.BEACH, InterestKind.PIER, InterestKind.LAKE)
        assertThrows(PlaceLookupException::class.java) {
            runBlocking { offline.interestPlaces(village, kinds, listOf("Smok")) }
        }
        assertEquals("One request to each of the two services", 2, requests)

        // What was found before the failure is good enough.
        val shaky = PhotonPlacesService { _, parameters ->
            if ("osm_tag" to "man_made:pier" in parameters) throw PlaceLookupException(PlaceLookupError.UNAVAILABLE)
            collection(place(5, "Plaża miejska", "natural", "beach"))
        }
        repeat(2) { assertEquals(listOf("Plaża miejska"), shaky.interestPlaces(village, kinds).map { it.name }) }
        // Finding nothing is no failure.
        val empty = PhotonPlacesService { _, _ -> collection() }
        assertEquals(emptyList<QuestPlace>(), empty.interestPlaces(village, kinds))
    }

    @Test
    fun nominatimLooksForTheBestInterestsWhenPhotonIsDown() = runBlocking {
        val asked = mutableListOf<String>()
        val service = PhotonPlacesService { path, parameters ->
            if (!path.startsWith("nominatim/")) throw PlaceLookupException(PlaceLookupError.NETWORK)
            val query = parameters.toMap().getValue("q").also { asked += it }
            fun entry(id: Int, name: String, category: String, type: String) = """{"osm_type":"way","osm_id":$id,
                "lat":"${village.latitude}","lon":"${village.longitude}","category":"$category","type":"$type",
                "name":"$name","address":{"country":"Poland"}}"""
            when (query) {
                "Smok" -> "[${entry(1, "Smok", "tourism", "artwork")},${entry(2, "Smok Bank", "amenity", "bank")}]"
                "[natural=beach]" -> "[${entry(3, "Plaża", "natural", "beach")}]"
                else -> "[]"
            }
        }
        val kinds = listOf(
            InterestKind.BEACH, InterestKind.PIER, InterestKind.LIGHTHOUSE, InterestKind.CAPE, InterestKind.MARINA,
        )
        val found = service.interestPlaces(village, kinds, listOf("Smok", "Drak"))

        assertEquals(listOf("Smok" to "Artwork", "Plaża" to "Beach"), found.map { it.name to it.category })
        assertEquals(
            listOf("Smok", "[natural=beach]", "[man_made=pier]", "[man_made=lighthouse]", "[natural=cape]"), asked,
        )
    }

    @Test
    fun aBeachIsSwappedForAnotherBeach() = runBlocking {
        val service = PhotonPlacesService { _, parameters ->
            if ("osm_tag" to "natural:beach" in parameters) collection(place(8, "Plaża 8", "natural", "beach"))
            else collection(square(7, "Square 7"))
        }
        suspend fun replacement(stop: QuestPlace) =
            service.replacementPlace(stop, null, 60, listOf(stop), emptySet())?.name

        assertEquals("Plaża 8", replacement(beach(1, 0.0)))
        assertEquals("Square 7", replacement(stop(1, village.latitude)))
    }

    @Test
    fun stopsFitTheAvailableTime() {
        // About 0.67 km between neighbours: a 30-minute walk has time for two of them, an hour for all three.
        val row = (0..2).map { stop(it, latitude = village.latitude + it * 0.006) }
        repeat(20) { seed ->
            assertEquals(2, pickStops(village, row, 30, Random(seed)).size)
            assertEquals(3, pickStops(village, row, 60, Random(seed)).size)
        }
        // Places more than a kilometre apart cannot share a 30-minute walk.
        val apart = listOf(stop(1, village.latitude), stop(2, village.latitude + 0.01))
        assertEquals(1, pickStops(village, apart, 30).size)
    }

    @Test
    fun preservesLookupFailuresInsteadOfInventingAnEmptyPoiResponse() {
        for (reason in listOf(PlaceLookupError.NETWORK, PlaceLookupError.UNAVAILABLE)) {
            val failure = PlaceLookupException(reason)
            val service = PhotonPlacesService { _, _ -> throw failure }

            val caught = assertThrows(PlaceLookupException::class.java) {
                runBlocking { service.chapterPlaces(village, 60) }
            }

            assertSame(failure, caught)
        }
    }

    @Test
    fun malformedPoiResponseStillFailsInsteadOfBecomingSettlementFallback() {
        val service = PhotonPlacesService { _, _ -> "{}" }

        val caught = assertThrows(PlaceLookupException::class.java) {
            runBlocking { service.chapterPlaces(village, 60) }
        }

        assertEquals(PlaceLookupError.UNAVAILABLE, caught.reason)
    }

    @Test
    fun fallsBackToNominatimWhenPhotonFailsAndSkipsPhotonDuringCooldown() = runBlocking {
        val paths = mutableListOf<String>()
        val service = PhotonPlacesService { path, parameters ->
            paths += path
            if (!path.startsWith("nominatim/")) throw PlaceLookupException(PlaceLookupError.NETWORK)
            assertEquals("nominatim/search", path)
            assertTrue(parameters.contains("featureType" to "settlement"))
            """[
                ${nominatimSettlement(2597485, "Gdansk", "city_district")},
                ${nominatimSettlement(1553098, "Gdańsk", "city")}
            ]"""
        }

        val first = service.searchCityResults("Gdansk")
        val second = service.searchCityResults("Gdansk city")

        assertEquals(listOf("relation:1553098"), first.cities.map { it.id })
        assertFalse(first.isPartial)
        assertEquals("Pomeranian Voivodeship", first.cities.single().region)
        assertEquals("Poland", first.cities.single().country)
        assertEquals(54.3482907, first.cities.single().latitude, 0.0)
        assertEquals(first.cities, second.cities)
        assertEquals(listOf("api/", "api/", "nominatim/search", "nominatim/search"), paths)
    }

    @Test
    fun aPhotonTimeoutGoesStraightToTheFallback() = runBlocking {
        val paths = mutableListOf<String>()
        val service = PhotonPlacesService { path, _ ->
            paths += path
            if (path == "api/") {
                throw PlaceLookupException(PlaceLookupError.NETWORK, java.net.SocketTimeoutException("slow"))
            }
            "[${nominatimSettlement(1553098, "Gdańsk", "city")}]"
        }

        val result = service.searchCityResults("Gdansk")

        assertEquals(listOf("api/", "nominatim/search"), paths)
        assertEquals(listOf("Gdańsk"), result.cities.map { it.name })
    }

    @Test
    fun nominatimFallbackFindsNearbyParksAndSquaresWithinTheRadius() = runBlocking {
        val amenities = mutableListOf<String>()
        val service = PhotonPlacesService { path, parameters ->
            if (path == "reverse/") throw PlaceLookupException(PlaceLookupError.UNAVAILABLE)
            assertEquals("nominatim/search", path)
            assertTrue(parameters.contains("bounded" to "1"))
            val amenity = parameters.first { it.first == "amenity" }.second
            amenities += amenity
            if (amenity == "park") {
                """[
                    {"osm_type":"way","osm_id":10,"lat":"54.7890","lon":"18.0815","category":"leisure","type":"park","name":"Near Park"},
                    {"osm_type":"way","osm_id":11,"lat":"54.9000","lon":"18.0815","category":"leisure","type":"park","name":"Far Park"},
                    {"osm_type":"way","osm_id":12,"lat":"54.7891","lon":"18.0816","category":"leisure","type":"park","name":""}
                ]"""
            } else {
                """[{"osm_type":"node","osm_id":20,"lat":"54.7885","lon":"18.0810","category":"place","type":"square","name":"Market Square"}]"""
            }
        }

        val places = service.chapterPlaces(village, 60)

        assertEquals(listOf("park", "square"), amenities)
        assertEquals(setOf("way:10", "node:20"), places.map { it.id }.toSet())
        assertEquals(setOf("Park", "Square"), places.map { it.category }.toSet())
    }

    @Test
    fun usesVerifiedPlacesFromEitherFallbackRequestAndRetriesIncompleteLookups() = runBlocking {
        for (failingAmenity in listOf("park", "square")) {
            var requests = 0
            val service = PhotonPlacesService { path, parameters ->
                if (path == "reverse/") throw PlaceLookupException(PlaceLookupError.UNAVAILABLE)
                requests++
                val amenity = parameters.first { it.first == "amenity" }.second
                if (requests <= 2 && amenity == failingAmenity) throw PlaceLookupException(PlaceLookupError.NETWORK)
                if (amenity == "park") {
                    """[{"osm_type":"way","osm_id":10,"lat":"54.7890","lon":"18.0815","category":"leisure","type":"park","name":"Near Park"}]"""
                } else {
                    """[{"osm_type":"node","osm_id":20,"lat":"54.7885","lon":"18.0810","category":"place","type":"square","name":"Market Square"}]"""
                }
            }

            val partial = service.chapterPlaces(village, 60)
            val recovered = service.chapterPlaces(village, 60)
            val cached = service.chapterPlaces(village, 60)

            val remainingId = if (failingAmenity == "park") "node:20" else "way:10"
            assertEquals(List(3) { remainingId }, partial.map { it.id })
            assertEquals(setOf("way:10", "node:20"), recovered.map { it.id }.toSet())
            assertEquals(recovered.toSet(), cached.toSet())
            assertEquals(4, requests)
        }
    }

    @Test
    fun neverTreatsAPartialEmptyLookupAsAnUnmappedSettlement() {
        val service = PhotonPlacesService { path, parameters ->
            if (path == "reverse/" || parameters.contains("amenity" to "square")) {
                throw PlaceLookupException(PlaceLookupError.NETWORK)
            }
            "[]"
        }
        val failure = assertThrows(PlaceLookupException::class.java) {
            runBlocking { service.chapterPlaces(village, 60) }
        }
        assertEquals(PlaceLookupError.NETWORK, failure.reason)
    }

    @Test
    fun emptyNominatimFallbackStillUsesTheSettlementArea() = runBlocking {
        val service = PhotonPlacesService { path, _ ->
            if (path == "reverse/") throw PlaceLookupException(PlaceLookupError.NETWORK)
            "[]"
        }

        val places = service.chapterPlaces(village, 30)

        assertTrue(places.all { it.isSettlementArea && it.id == village.id })
    }

    @Test
    fun settlementAtUsesTheNearestPhotonSettlement() = runBlocking {
        val service = PhotonPlacesService { path, parameters ->
            assertEquals("reverse/", path)
            assertTrue(parameters.contains("osm_tag" to "place:city"))
            assertTrue(parameters.contains("osm_tag" to "place:village"))
            collection(settlement(1553098, "Gdansk", "city", "Poland"), settlement(2, "Krępiec", "village", "Poland"))
        }

        assertEquals("node:1553098", service.settlementAt(54.352, 18.6466).id)
    }

    @Test
    fun settlementAtFallsBackToNominatimAndResolvesADistrictToItsCity() = runBlocking {
        val paths = mutableListOf<String>()
        val service = PhotonPlacesService { path, parameters ->
            paths += path
            when (path) {
                "reverse/" -> throw PlaceLookupException(PlaceLookupError.NETWORK)
                "nominatim/reverse" -> """{
                    "osm_type":"relation","osm_id":2597485,"lat":"54.37","lon":"18.61",
                    "addresstype":"city_district","name":"Gdansk",
                    "address":{"city_district":"Gdansk","city":"Gdańsk","state":"Pomeranian Voivodeship","country":"Poland"}
                }"""
                else -> {
                    assertTrue(parameters.contains("q" to "Gdańsk, Pomeranian Voivodeship, Poland"))
                    """[
                        {"osm_type":"node","osm_id":9,"lat":"50.0","lon":"20.0","addresstype":"village","name":"Gdańsk",
                         "address":{"state":"Lesser Poland","country":"Poland"}},
                        ${nominatimSettlement(1553098, "Gdańsk", "city")}
                    ]"""
                }
            }
        }

        val city = service.settlementAt(54.352, 18.6466)

        assertEquals("relation:1553098", city.id)
        assertEquals(listOf("reverse/", "nominatim/reverse", "nominatim/search"), paths)
    }

    @Test
    fun settlementAtReportsNotFoundWhenNothingIsMapped() {
        val service = PhotonPlacesService { path, _ ->
            if (path == "reverse/") collection() else """{"error":"Unable to geocode"}"""
        }

        val caught = assertThrows(PlaceLookupException::class.java) {
            runBlocking { service.settlementAt(0.0, -30.0) }
        }

        assertEquals(PlaceLookupError.NOT_FOUND, caught.reason)
    }

    @Test
    fun aReplacementStopIsNewAndOnTheWayToTheNextOne() {
        val blocked = stop(1, 54.780)
        val next = stop(2, 54.790)
        val behind = stop(3, 54.779)
        val between = stop(4, 54.785)
        val namesake = stop(5, 54.781).copy(name = "square 2")
        val nearby = listOf(blocked, namesake, behind, between, next)
        fun replacement(next: QuestPlace?, rejected: Set<String> = emptySet()) =
            pickReplacement(blocked, next, nearby, inAdventure = listOf(blocked, stop(2, 54.790)), rejectedIds = rejected)

        assertEquals(between, replacement(next))
        // Without a next stop the closest place wins, and a place turned down before never comes back.
        assertEquals(behind, replacement(next = null))
        assertEquals(between, replacement(next = null, rejected = setOf(behind.id)))
        assertNull(replacement(next, rejected = setOf(behind.id, between.id)))
    }

    @Test
    fun aKnownPlaceIsWorthASmallDetourAndAClosedOneIsNoReplacement() = runBlocking {
        val blocked = stop(1, village.latitude)
        val closest = stop(2, village.latitude + 0.002)
        val known = stop(3, village.latitude + 0.004)
        val famousButFar = stop(4, village.latitude + 0.010)
        val nearby = listOf(blocked, closest, known, famousButFar)
        fun replacement(notable: Map<String, Int>) =
            pickReplacement(blocked, null, nearby, listOf(blocked), emptySet(), notable = notable)
        assertEquals(closest, replacement(emptyMap()))
        assertEquals(known, replacement(mapOf(known.id to 1, famousButFar.id to 2)))
        assertEquals(closest, replacement(mapOf(closest.id to 2, known.id to 2)))

        val service = PhotonPlacesService { _, _ -> collection(square(1, "Square 1"), square(7, "Barracks Yard"), square(8, "Open Square")) }
        val ids = mutableListOf<String>()
        suspend fun found(closed: (QuestPlace) -> Boolean) =
            service.replacementPlace(blocked, null, 60, listOf(blocked), emptySet()) { places ->
                ids += places.map { it.id }
                PlaceSurvey(unsuitable = places.filter(closed).map { it.id }.toSet())
            }?.name
        val usual = found { false }
        assertTrue(ids.isNotEmpty())
        assertEquals(if (usual == "Open Square") "Barracks Yard" else "Open Square", found { it.name == usual })
        assertNull(found { true })
    }

    @Test
    fun aReplacementLeadsToANewPlaceUnlessItIsTooFar() = runBlocking {
        val blocked = stop(1, village.latitude)
        val seen = stop(2, village.latitude + 0.002)
        val new = stop(3, village.latitude + 0.005)
        val newAndKnown = stop(4, village.latitude + 0.006)
        val newButFar = stop(5, village.latitude + 0.012)
        fun replacement(vararg nearby: QuestPlace, earlier: List<QuestPlace> = listOf(seen), notable: Map<String, Int> = emptyMap()) =
            pickReplacement(blocked, null, nearby.toList(), listOf(blocked), emptySet(), notable = notable, earlierStops = earlier)

        assertEquals(new, replacement(seen, new, newButFar))
        assertEquals(newAndKnown, replacement(seen, new, newAndKnown, notable = mapOf(newAndKnown.id to 1)))
        // Being new counts for more than being known, but not for a walk across the town.
        assertEquals(new, replacement(seen, new, notable = mapOf(seen.id to 3)))
        assertEquals(seen, replacement(seen, newButFar))
        // Without anything new, and on the first walk, the usual rules hold.
        assertEquals(seen, replacement(seen, new, earlier = listOf(seen, new)))
        assertEquals(seen, replacement(seen, new, earlier = emptyList(), notable = mapOf(new.id to 1)))

        val service = PhotonPlacesService { _, _ -> collection(square(1, "Square 1"), square(7, "Barracks Yard"), square(8, "Open Square")) }
        suspend fun found(earlier: List<QuestPlace>) =
            checkNotNull(service.replacementPlace(blocked, null, 60, listOf(blocked), emptySet(), earlierStops = earlier))
        val usual = found(emptyList())
        assertNotEquals(usual.name, found(listOf(usual)).name)
    }

    @Test
    fun aReplacementIsSearchedAroundTheBlockedStopWithNamesLikeIts() = runBlocking {
        val requests = mutableListOf<List<Pair<String, String>>>()
        val service = PhotonPlacesService({ MapLanguage.RUSSIAN }) { path, parameters ->
            assertEquals("reverse/", path)
            requests += parameters
            collection(square(1, "Сенатская площадь"), square(7, "Манежная площадь"))
        }
        suspend fun replacementFor(name: String) = service.replacementPlace(
            unreachable = stop(1, village.latitude).copy(name = name), next = null, durationMinutes = 30,
            inAdventure = emptyList(), rejectedIds = emptySet(),
        )

        assertEquals("Манежная площадь", replacementFor("Сенатская площадь")?.name)
        replacementFor("Plac Zamkowy")

        assertEquals(listOf("default", "en"), requests.map { it.toMap()["lang"] }.distinct())
        assertEquals("1.0", requests.first().toMap()["radius"])
        assertEquals(village.latitude.toString(), requests.first().toMap()["lat"])
    }

    @Test
    fun nothingElseNearbyGivesNoReplacementAndAFailureIsReported() {
        val blocked = stop(1, village.latitude)
        fun replacement(service: PhotonPlacesService) = runBlocking {
            service.replacementPlace(blocked, null, 60, listOf(blocked), emptySet())
        }

        assertNull(replacement(PhotonPlacesService { _, _ -> collection(square(1, "Square 1")) }))
        assertThrows(PlaceLookupException::class.java) {
            replacement(PhotonPlacesService { _, _ -> throw PlaceLookupException(PlaceLookupError.NETWORK) })
        }
        // Parks answered with the blocked stop alone and squares failed, so there may still be another place.
        val partial = PhotonPlacesService { _, parameters ->
            if ("amenity" to "park" !in parameters) throw PlaceLookupException(PlaceLookupError.NETWORK)
            """[{"osm_type":"node","osm_id":1,"lat":"${village.latitude}","lon":"${village.longitude}",
                "category":"leisure","type":"park","name":"Square 1","address":{"country":"Poland"}}]"""
        }
        val failure = assertThrows(PlaceLookupException::class.java) { replacement(partial) }
        assertEquals(PlaceLookupError.UNAVAILABLE, failure.reason)
    }

    @Test
    fun namesakesInOneRegionAreToldApartByTheirDistrict() = runBlocking {
        fun village(id: Int, latitude: Double, county: String, municipality: String = "") = """
            {"osm_type":"node","osm_id":$id,"lat":"$latitude","lon":"35.0","addresstype":"village","name":"Ивановка",
             "address":{"municipality":"$municipality","county":"$county","state":"Курская область","country":"Россия","country_code":"ru"}}
        """
        val service = PhotonPlacesService({ MapLanguage.RUSSIAN }) { _, _ ->
            listOf(
                village(1, 51.0, "Рыльский район", "Крупецкой сельсовет"),
                village(2, 52.0, "Курский район", "Полевской сельсовет"),
                village(3, 53.0, "Курский район", "Нижнемедведицкий сельсовет"),
            ).toString()
        }

        assertEquals(
            listOf(
                "Ивановка, Рыльский район, Курская область, Россия",
                "Ивановка, Полевской сельсовет, Курский район, Курская область, Россия",
                "Ивановка, Нижнемедведицкий сельсовет, Курский район, Курская область, Россия",
            ),
            service.searchCities("Ивановка").map { it.displayName },
        )
        val single = PhotonPlacesService({ MapLanguage.RUSSIAN }) { _, _ -> "[${village(1, 51.0, "Рыльский район")}]" }
        assertEquals("Ивановка, Курская область, Россия", single.searchCities("Ивановка").single().displayName)
    }

    @Test
    fun onlyTheBestMatchWithoutNamesakesNeedsNoConfirmation() {
        val gdansk = village.copy(id = "node:1", name = "Gdańsk")
        val similar = village.copy(id = "node:2", name = "Starogard Gdański")
        fun match(query: String, vararg cities: QuestCity) = QuestCity.obviousMatch(cities.toList(), query)

        assertEquals(gdansk, match(" gdansk, Poland", gdansk, similar))
        assertEquals(gdansk, match("Gdańsk", gdansk))
        assertNull(match("Gdańsk", similar, gdansk))
        assertNull(match("Gdańsk", gdansk, gdansk.copy(id = "node:3", country = "Elsewhere")))
        assertNull(match("Gdynia", gdansk))
        assertNull(match("Helsinki", gdansk.copy(name = "Hel")))
        assertNull(match("Гданьск", gdansk))
        assertNull(match("Gdańsk"))
    }

    private fun nominatimSettlement(id: Long, name: String, addressType: String) = """
        {
            "osm_type":"relation","osm_id":$id,"lat":"54.3482907","lon":"18.6540233",
            "category":"boundary","type":"administrative","addresstype":"$addressType","name":"$name",
            "address":{"state":"Pomeranian Voivodeship","country":"Poland","country_code":"pl"}
        }
    """.trimIndent()

    private fun collection(vararg features: String) = """{"features":[${features.joinToString()}]}"""

    private fun stop(id: Int, latitude: Double) = QuestPlace(
        id = "node:$id", name = "Square $id", category = "Square",
        latitude = latitude, longitude = village.longitude,
        sourceUrl = "https://www.openstreetmap.org/node/$id",
    )

    private fun beach(id: Int, latitudeOffset: Double) =
        stop(id, village.latitude + latitudeOffset).copy(name = "Plaża $id", category = InterestKind.BEACH.category)

    private fun place(id: Int, name: String, key: String, value: String) = """
        {
            "properties":{"osm_type":"N","osm_id":$id,"name":"$name","osm_key":"$key","osm_value":"$value","countrycode":"PL"},
            "geometry":{"type":"Point","coordinates":[18.082,54.789]}
        }
    """.trimIndent()

    private fun square(
        id: Int, name: String, country: String = "Poland", countryCode: String = "PL", latitude: Double = 54.789,
    ) = """
        {
            "properties":{"osm_type":"N","osm_id":$id,"name":"$name","osm_key":"place","osm_value":"square",
                "country":"$country","countrycode":"$countryCode"},
            "geometry":{"type":"Point","coordinates":[18.082,$latitude]}
        }
    """.trimIndent()

    private fun settlement(
        id: Long,
        name: String,
        type: String,
        country: String,
        latitude: Double = 54.7887218,
    ) = """
        {
            "properties":{"osm_type":"N","osm_id":$id,"name":"$name",
                "osm_key":"place","osm_value":"$type","country":"$country"},
            "geometry":{"type":"Point","coordinates":[18.0812105,$latitude]}
        }
    """.trimIndent()
}
