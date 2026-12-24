package com.example.sidequest.domain.adventure

data class QuestProgress(
    val adventure: Adventure,
    val completedChapters: Int,
    val discoveries: List<QuestDiscovery> = emptyList(),
    val artifacts: List<QuestArtifact> = emptyList(),
    val startedAtEpochMillis: Long? = null,
    val completedAtEpochMillis: Long? = null,
    val abandonedAtEpochMillis: Long? = null,
    /** The ending AI wrote from the player's discoveries; null until it is written. */
    val epilogue: String? = null,
) {
    val currentChapter: AdventureChapter?
        get() = if (isActive) adventure.chapters.getOrNull(completedChapters) else null

    val isComplete: Boolean
        get() = completedChapters == adventure.chapters.size

    val isAbandoned: Boolean
        get() = abandonedAtEpochMillis != null

    val isActive: Boolean
        get() = !isComplete && !isAbandoned

    val pendingDiscovery: QuestDiscovery?
        get() = if (!isActive) null else discoveries.firstOrNull {
            it.chapterIndex == completedChapters - 1 &&
                it.adaptationState == DiscoveryAdaptationState.PENDING
        }
}
