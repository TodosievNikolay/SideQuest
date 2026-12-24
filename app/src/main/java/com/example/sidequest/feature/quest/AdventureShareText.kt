package com.example.sidequest.feature.quest

import com.example.sidequest.domain.adventure.QuestProgress

/**
 * Plain text for the Android share sheet: the adventure, the chapters the player finished with their
 * places, the player's own discovery notes and the ending written from them. Nothing is sent anywhere unless the player shares it.
 */
internal fun adventureShareText(quest: QuestProgress, heading: String, footer: String): String = buildString {
    appendLine(heading)
    appendLine(quest.adventure.title)
    quest.adventure.cityName?.let(::appendLine)
    quest.adventure.chapters.take(quest.completedChapters).forEachIndexed { index, chapter ->
        appendLine()
        val place = chapter.place?.name?.let { " · $it" }.orEmpty()
        appendLine("${index + 1}. ${chapter.title}$place")
        quest.discoveries.firstOrNull { it.chapterIndex == index }?.text?.trim()?.takeIf(String::isNotEmpty)?.let {
            appendLine("   “$it”")
        }
    }
    quest.epilogue?.let {
        appendLine()
        appendLine(it)
    }
    appendLine()
    append(footer)
}
