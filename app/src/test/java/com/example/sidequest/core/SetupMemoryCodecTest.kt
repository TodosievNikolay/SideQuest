package com.example.sidequest.core

import com.example.sidequest.domain.adventure.AdventureMood
import com.example.sidequest.domain.adventure.AdventureParty
import com.example.sidequest.domain.adventure.QuestCity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SetupMemoryCodecTest {
    private val city = QuestCity(
        id = "relation:1553098",
        name = "Gdańsk",
        region = "Pomeranian Voivodeship",
        country = "Poland",
        latitude = 54.3482907,
        longitude = 18.6540233,
        sourceUrl = "https://www.openstreetmap.org/relation/1553098",
        countryCode = "PL",
    )

    @Test
    fun cityRoundTrips() {
        assertEquals(city, SetupMemoryCodec.decodeCity(SetupMemoryCodec.encodeCity(city)))
    }

    @Test
    fun aCitySavedBeforeCountryCodesStillLoads() {
        val saved = SetupMemoryCodec.encodeCity(city).replace(",\"countryCode\":\"PL\"", "")
        assertEquals(city.copy(countryCode = ""), SetupMemoryCodec.decodeCity(saved))
    }

    @Test
    fun setupRoundTrips() {
        val setup = SavedSetup(90, AdventureMood.CHILL, AdventureParty.GROUP, "street art, \"quotes\"")
        assertEquals(setup, SetupMemoryCodec.decodeSetup(SetupMemoryCodec.encodeSetup(setup)))
    }

    @Test
    fun unreadableOrUnsafeCityDecodesToNull() {
        assertNull(SetupMemoryCodec.decodeCity("not json"))
        assertNull(SetupMemoryCodec.decodeCity("[]"))
        assertNull(SetupMemoryCodec.decodeCity(SetupMemoryCodec.encodeCity(city.copy(latitude = 91.0))))
        assertNull(SetupMemoryCodec.decodeCity(SetupMemoryCodec.encodeCity(city.copy(name = " "))))
        assertNull(
            SetupMemoryCodec.decodeCity(SetupMemoryCodec.encodeCity(city.copy(sourceUrl = "https://example.com/x"))),
        )
    }

    @Test
    fun setupWithUnknownValuesDecodesToNull() {
        assertNull(SetupMemoryCodec.decodeSetup("""{"durationMinutes":45,"mood":"CHILL","party":"SOLO","interests":""}"""))
        assertNull(SetupMemoryCodec.decodeSetup("""{"durationMinutes":60,"mood":"ANGRY","party":"SOLO","interests":""}"""))
        assertNull(SetupMemoryCodec.decodeSetup("""{"durationMinutes":60,"mood":"CHILL","party":"CROWD","interests":""}"""))
    }

    @Test
    fun overlongInterestsAreTrimmedToTheRequestLimit() {
        val json = """{"durationMinutes":60,"mood":"CHILL","party":"SOLO","interests":"${"a".repeat(400)}"}"""
        assertEquals(300, SetupMemoryCodec.decodeSetup(json)?.interests?.length)
    }
}
