package com.example.sidequest.core.ui

import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** "24 Dec 2026" in the phone's order; null when the time isn't known. */
internal fun shortDate(epochMillis: Long?): String? = epochMillis?.takeIf { it > 0 }?.let {
    try {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()))
    } catch (_: DateTimeException) {
        null
    }
}
