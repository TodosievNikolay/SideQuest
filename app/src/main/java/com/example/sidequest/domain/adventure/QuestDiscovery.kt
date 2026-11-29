package com.example.sidequest.domain.adventure

data class QuestDiscovery(
    val chapterIndex: Int,
    val text: String,
    val choice: DiscoveryChoice?,
    val adaptationState: DiscoveryAdaptationState,
) {
    companion object {
        const val MAX_TEXT_LENGTH = 300
    }
}

enum class DiscoveryChoice { EXAMINE, CONNECT }

enum class DiscoveryAdaptationState { PENDING, APPLIED, KEPT_ORIGINAL }
