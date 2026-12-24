package com.example.sidequest.domain.adventure

import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

enum class WalkLight { DAYLIGHT, TWILIGHT, DARK }

/** Whether an adventure started now is mostly walked without daylight. */
fun Adventure.isWalkAfterSunset(now: Instant = Instant.now()): Boolean {
    val start = chapters.stops.firstOrNull() ?: return false
    val middle = now + Duration.ofMinutes(estimatedDurationMinutes / 2L)
    return WalkConditions.at(start.latitude, start.longitude, middle).light != WalkLight.DAYLIGHT
}

/** What it is like outside: [season] is null in the tropics, where the four seasons mean little. */
data class WalkConditions(val season: String?, val light: WalkLight) {
    companion object {
        /** Worked out from the position of the sun, so neither the weather nor the city's time zone is needed. */
        fun at(latitude: Double, longitude: Double, time: Instant = Instant.now()): WalkConditions {
            val altitude = sunAltitude(latitude, longitude, time)
            return WalkConditions(
                season = season(latitude, time.atZone(ZoneOffset.UTC).monthValue),
                light = when {
                    altitude > 2.0 -> WalkLight.DAYLIGHT
                    altitude > -6.0 -> WalkLight.TWILIGHT
                    else -> WalkLight.DARK
                },
            )
        }

        private fun season(latitude: Double, month: Int): String? {
            if (abs(latitude) < 23.5) return null
            val northernMonth = if (latitude > 0) month else (month + 5) % 12 + 1
            return when (northernMonth) {
                12, 1, 2 -> "winter"
                in 3..5 -> "spring"
                in 6..8 -> "summer"
                else -> "autumn"
            }
        }

        /** Degrees above the horizon, by the low-precision formulas of the Astronomical Almanac (within a degree). */
        internal fun sunAltitude(latitude: Double, longitude: Double, time: Instant): Double {
            val days = time.toEpochMilli() / 86_400_000.0 - 10_957.5
            val anomaly = Math.toRadians(357.529 + 0.98560028 * days)
            val eclipticLongitude = Math.toRadians(
                280.459 + 0.98564736 * days + 1.915 * sin(anomaly) + 0.020 * sin(2 * anomaly),
            )
            val tilt = Math.toRadians(23.439 - 0.00000036 * days)
            val rightAscension = atan2(cos(tilt) * sin(eclipticLongitude), cos(eclipticLongitude))
            val declination = asin(sin(tilt) * sin(eclipticLongitude))
            val siderealDegrees = (18.697374558 + 24.06570982441908 * days) * 15
            val hourAngle = Math.toRadians(siderealDegrees + longitude) - rightAscension
            val latitudeRadians = Math.toRadians(latitude)
            return Math.toDegrees(
                asin(sin(latitudeRadians) * sin(declination) + cos(latitudeRadians) * cos(declination) * cos(hourAngle)),
            )
        }
    }
}
