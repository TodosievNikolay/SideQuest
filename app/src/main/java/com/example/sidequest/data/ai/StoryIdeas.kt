package com.example.sidequest.data.ai

import com.example.sidequest.domain.adventure.WalkLight
import kotlin.random.Random

/** Picks the idea for the next story and remembers the latest ones, so that they don't come back soon. */
class StoryIdeas(
    private val load: () -> List<String>,
    private val save: (List<String>) -> Unit,
) {
    internal fun next(light: WalkLight, random: Random = Random.Default): StorySeed =
        StorySeed.random(light, random, recent = load())

    /** Only for a story that was written: an idea lost to a failed request is still new to the player. */
    internal fun used(seed: StorySeed) = save((listOf(seed.genre, seed.hook) + seed.taskStyles + load()).take(MEMORY))

    private companion object {
        /** Five entries per story, for the last 15 stories. */
        const val MEMORY = 75
    }
}
