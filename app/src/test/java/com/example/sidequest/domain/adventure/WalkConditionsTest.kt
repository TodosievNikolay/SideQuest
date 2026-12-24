package com.example.sidequest.domain.adventure

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class WalkConditionsTest {
    @Test
    fun theSunStandsWhereTheAlmanacPutsIt() {
        // Greenwich at noon: 90° − latitude ± the tilt of the Earth on the solstices.
        assertEquals(61.96, WalkConditions.sunAltitude(51.4779, 0.0, Instant.parse("2026-06-21T12:02:00Z")), 0.3)
        assertEquals(15.09, WalkConditions.sunAltitude(51.4779, 0.0, Instant.parse("2026-12-21T11:58:00Z")), 0.3)
        // The equinox sun is overhead at the equator, on the other side of the world too.
        assertEquals(90.0, WalkConditions.sunAltitude(0.0, 180.0, Instant.parse("2026-03-20T00:07:00Z")), 0.6)
    }

    @Test
    fun aJanuaryEveningInWarsawIsDark() {
        // In Warsaw the sun sets at 15:45 local time on 10 January, and civil twilight ends about 16:24.
        fun light(time: String) = WalkConditions.at(52.2319, 21.0067, Instant.parse("2027-01-10T${time}:00Z")).light

        assertEquals(WalkLight.DAYLIGHT, light("11:00"))
        assertEquals(WalkLight.TWILIGHT, light("14:55"))
        assertEquals(WalkLight.DARK, light("16:00"))
        assertEquals(WalkLight.DARK, light("23:30"))
        // The same moment is a sunny morning in New York and broad daylight in summery Sydney's next day.
        val moment = Instant.parse("2027-01-10T16:00:00Z")
        assertEquals(WalkConditions("winter", WalkLight.DAYLIGHT), WalkConditions.at(40.71, -74.0, moment))
        assertEquals(WalkConditions("summer", WalkLight.DAYLIGHT), WalkConditions.at(-33.87, 151.21, moment.plusSeconds(8 * 3600)))
    }

    @Test
    fun seasonsAreSwappedSouthOfTheEquatorAndLeftOutInTheTropics() {
        fun season(latitude: Double, month: String) =
            WalkConditions.at(latitude, 0.0, Instant.parse("2026-$month-15T12:00:00Z")).season

        assertEquals(listOf("winter", "spring", "summer", "autumn", "winter"), listOf("01", "04", "07", "10", "12").map { season(50.0, it) })
        assertEquals(listOf("summer", "autumn", "winter", "spring", "summer"), listOf("01", "04", "07", "10", "12").map { season(-35.0, it) })
        assertEquals(null, season(1.35, "07"))
    }
}
