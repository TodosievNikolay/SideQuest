package com.example.sidequest.feature.journal

import com.example.sidequest.domain.adventure.QuestProgress
import java.text.Normalizer
import java.util.Locale

internal enum class JournalFilter { ALL, ACTIVE, COMPLETED, ENDED }

internal val QuestProgress.journalFilter: JournalFilter
    get() = when {
        isComplete -> JournalFilter.COMPLETED
        isAbandoned -> JournalFilter.ENDED
        else -> JournalFilter.ACTIVE
    }

/** Keep the original display names, including accents. Only the local search index is folded. */
private fun String.searchKey(): String =
    Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(marks, "").replace('ł', 'l')

private val marks = Regex("\\p{M}+")
private val spaces = Regex("\\s+")

internal class JournalSearch(quests: List<QuestProgress>) {
    val filters = setOf(JournalFilter.ALL) + quests.map { it.journalFilter }
    private val entries = quests.map { quest ->
        val text = buildList {
            add(quest.adventure.title)
            quest.adventure.cityName?.let(::add)
            quest.adventure.chapters.forEach { chapter ->
                chapter.place?.name?.let(::add)
                add(chapter.title)
            }
            quest.discoveries.forEach { add(it.text) }
            quest.epilogue?.let(::add)
        }.joinToString(" ").searchKey()
        quest to text
    }

    fun find(query: String, filter: JournalFilter): List<QuestProgress> {
        val words = query.trim().searchKey().split(spaces).filter(String::isNotEmpty)
        return entries.mapNotNull { (quest, text) ->
            quest.takeIf {
                (filter == JournalFilter.ALL || filter == quest.journalFilter) && words.all { it in text }
            }
        }
    }
}
