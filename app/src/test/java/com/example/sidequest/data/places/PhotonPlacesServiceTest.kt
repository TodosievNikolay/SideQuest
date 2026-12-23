package com.example.sidequest.data.places

import com.example.sidequest.domain.adventure.QuestCity
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.isSettlementArea
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
                    settlement(3, "Odessa", "village", "United States"),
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
        val service = PhotonPlacesService { _, _ ->
            requests++
            collection()
        }

        val caught = assertThrows(PlaceLookupException::class.java) {
            runBlocking { service.searchCities("Missing settlement") }
        }

        assertEquals(PlaceLookupError.NOT_FOUND, caught.reason)
        assertEquals(2, requests)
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
        assertEquals(1, requests)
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

    private fun nominatimSettlement(id: Long, name: String, addressType: String) = """
        {
            "osm_type":"relation","osm_id":$id,"lat":"54.3482907","lon":"18.6540233",
            "category":"boundary","type":"administrative","addresstype":"$addressType","name":"$name",
            "address":{"state":"Pomeranian Voivodeship","country":"Poland"}
        }
    """.trimIndent()

    private fun collection(vararg features: String) = """{"features":[${features.joinToString()}]}"""

    private fun settlement(id: Long, name: String, type: String, country: String) = """
        {
            "properties":{"osm_type":"N","osm_id":$id,"name":"$name",
                "osm_key":"place","osm_value":"$type","country":"$country"},
            "geometry":{"type":"Point","coordinates":[18.0812105,54.7887218]}
        }
    """.trimIndent()
}
