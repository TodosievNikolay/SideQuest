package com.example.sidequest.domain.adventure

data class ExplorerProfile(
    val player: PlayerProgress,
    val completedQuests: Int,
    val totalAdventures: Int,
    val completedMissions: Int,
    val discoveries: Int,
    val artifacts: Int,
    val achievements: Set<Achievement>,
) {
    companion object {
        fun fromQuests(quests: List<QuestProgress>): ExplorerProfile {
            val completedQuests = quests.count(QuestProgress::isComplete)
            val completedMissions = quests.sumOf(QuestProgress::completedChapters)
            val discoveries = quests.sumOf { it.discoveries.size }
            val artifacts = quests.sumOf { quest ->
                quest.artifacts.count { it.chapterIndex < quest.completedChapters }
            }
            val achievements = buildSet {
                if (completedQuests >= 1) add(Achievement.FIRST_QUEST)
                if (completedQuests >= 3) add(Achievement.THREE_QUESTS)
                if (discoveries >= 5) add(Achievement.FIVE_DISCOVERIES)
                if (artifacts >= 1) add(Achievement.FIRST_PHOTO)
            }
            return ExplorerProfile(
                player = PlayerProgress.fromCompletedChapters(completedMissions.toLong()),
                completedQuests = completedQuests,
                totalAdventures = quests.size,
                completedMissions = completedMissions,
                discoveries = discoveries,
                artifacts = artifacts,
                achievements = achievements,
            )
        }
    }
}

enum class Achievement { FIRST_QUEST, THREE_QUESTS, FIVE_DISCOVERIES, FIRST_PHOTO }
