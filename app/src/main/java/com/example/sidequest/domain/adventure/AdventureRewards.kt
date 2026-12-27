package com.example.sidequest.domain.adventure

import java.time.ZoneId

/** What finishing one adventure changed in the player's profile. */
data class AdventureRewards(
    /** The level reached with this adventure; null when the level stayed the same. */
    val newLevel: Long?,
    val achievements: List<Achievement>,
    /** Places the player had never been to before. */
    val newPlaces: Int = 0,
) {
    companion object {
        /** Compares the profile with and without [quest]. Adventures finished later don't count as its reward. */
        fun of(
            quest: QuestProgress,
            journal: List<QuestProgress>,
            zone: ZoneId = ZoneId.systemDefault(),
        ): AdventureRewards? {
            val finishedAt = quest.completedAtEpochMillis
            if (finishedAt == null || !quest.isComplete) return null
            val earlier = journal.filter {
                val endedAt = it.completedAtEpochMillis ?: it.abandonedAtEpochMillis ?: 0L
                it.adventure.id != quest.adventure.id && !it.isActive && endedAt <= finishedAt
            }
            val before = ExplorerProfile.fromQuests(earlier, finishedAt, zone)
            val after = ExplorerProfile.fromQuests(listOf(quest) + earlier, finishedAt, zone)
            return AdventureRewards(
                newLevel = after.player.level.takeIf { it > before.player.level },
                achievements = Achievement.entries.filter { it in after.achievements && it !in before.achievements },
                newPlaces = after.places - before.places,
            )
        }
    }
}
