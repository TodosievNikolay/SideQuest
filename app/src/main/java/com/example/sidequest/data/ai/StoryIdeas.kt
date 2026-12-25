package com.example.sidequest.data.ai

import com.example.sidequest.domain.adventure.InterestKind
import com.example.sidequest.domain.adventure.WalkLight
import kotlin.random.Random

/** Picks the idea for the next story and remembers the latest ones, so that they don't come back soon. */
class StoryIdeas(
    private val load: () -> List<String>,
    private val save: (List<String>) -> Unit,
) {
    /** [stops] are the kinds of the three places, null where the map only knows the settlement. */
    internal fun next(light: WalkLight, stops: List<InterestKind?>, random: Random = Random.Default): StorySeed =
        StorySeed.random(light, random, recent = load(), stops = stops)

    /** Only for a story that was written: an idea lost to a failed request is still new to the player. */
    internal fun used(seed: StorySeed) = save((listOf(seed.genre, seed.hook) + seed.taskStyles + load()).take(MEMORY))

    private companion object {
        /** Five entries per story, for the last 15 stories. */
        const val MEMORY = 75
    }
}

internal data class StorySeed(val genre: String, val hook: String, val taskStyles: List<String>) {
    companion object {
        private const val SUN_TASK = "track a direction using shadows or the wind"
        private const val SECRET_BASE_TASK = "choose a secret base and justify it"

        /** The first needs shadows, and the second sends the player looking for a hidden corner. */
        internal val DAYLIGHT_TASKS = setOf(SUN_TASK, SECRET_BASE_TASK)
        private val genres = listOf(
            "detective noir", "cozy fairy tale", "spy thriller", "time-travel mix-up", "nature documentary",
            "heist caper", "urban legend", "space explorer stranded on Earth", "ghost story for kids",
            "pirate treasure hunt", "secret society initiation", "wizard's apprentice exam",
            "post-apocalyptic scavenger", "archaeologist from the year 3000", "lost-pet rescue mission",
            "superhero origin story", "alien anthropologist report", "royal court intrigue",
            "film director scouting locations", "fantasy quest for a magical ingredient",
        )
        private val hooks = listOf(
            "a message arrives from the player's future self", "a local spirit has lost its name",
            "the city's colors are slowly fading", "someone swapped two places in the night",
            "a famous expedition left one task unfinished", "a bird is collecting evidence of something",
            "the player was mistaken for a legendary hero", "a map turns out to be upside down",
            "a rival team is one step ahead", "an invisible creature needs a new home",
            "time is running ten minutes slow here", "a forgotten holiday must be revived today",
            "a robot is learning what 'beautiful' means", "the wind keeps carrying the same word",
            "a stranger's diary describes this place differently", "a statue is bored and wants a story",
        )

        /** These fit anywhere, so a story has only one of them when the places offer something of their own. */
        private val anywhere = listOf(
            "listen with open eyes and write down three sounds", "pick a winner between two things by your own criteria",
            "invent a name and a backstory for an object", "walk a small loop and note what changes",
            "find something older than the player and something newer", "describe a way across this spot by three landmarks, as on a treasure map",
            SECRET_BASE_TASK, "write a two-line poem about one detail", "spot something that does not fit and explain why",
            "act out a short scene quietly", "find a view that would make a good postcard", SUN_TASK,
        )

        private val figures = listOf(
            "decide what happened a second before the moment the artwork shows",
            "find the smallest detail the artist added and give it a part in the story",
            "look at the artwork from two sides or distances and choose the one that tells more",
            "take on the pose or the mood of the artwork for a few seconds and name the feeling",
            "find what the artwork looks or points at and go a few steps that way",
            "give the artwork a title of your own and one reason for it",
            "write the one line the artwork would say in the story",
        )
        private val fountains = listOf(
            "walk around the fountain and count your steps", "count the places where water could come out",
            "find the most decorated part of the fountain and say what it guards",
            "choose the side of the fountain where a character would wait, and say why",
            "decide what a coin thrown into this fountain would buy in the story",
        )
        private val greenery = listOf(
            "pick the tree or bush with the most character and give it a job", "count your steps along one path and use the number",
            "choose the bench with the best view and say who has it reserved",
            "find where two paths meet and decide which one the character took",
            "find a trace that an animal, a gardener, or a visitor left",
            "compare how the edge of the park and its middle sound",
        )
        private val squares = listOf(
            "choose the house on the square where a character lives, by one detail of its front",
            "find a number, a sign, or a clock on the square and use it in the story",
            "stand where most paths across the square meet and count them",
            "find the highest and the lowest interesting detail on the houses around",
            "cross the square in the character's way of walking and count the steps",
            "decide what the story's market on this square would sell and where its best stall stands",
        )
        private val waters = listOf(
            "listen to the water for a minute and describe its rhythm in the words of the story",
            "name a boat for the story after something in sight", "choose the best spot for a lookout and say what for",
            "write a message for a bottle in one sentence", "compare how the air smells or feels here and a few steps inland",
            "walk along the water, count thirty steps, and note what is new",
        )
        private val oldWalls = listOf(
            "choose where a guard would stand and say what they would see",
            "find a stone, a brick, or a mark that must have a story and tell it in one sentence",
            "decide how the character would get in unnoticed, without trying it",
            "count your steps along or across the old walls and use the number",
            "find a trace of a repair and decide what happened",
        )
        private val buildings = listOf(
            "find the detail of the front that best gives away what is inside",
            "read the sign or a poster outside and use one word of it in the story",
            "choose the window where a character works and say what they do there",
            "decide what the building would say to people who hurry past",
            "find a shape on the front that comes back at least three times",
        )
        private val views = listOf(
            "find three things in the view that belong to the story", "choose the roof under which the story began",
            "point out the way the character fled and name two landmarks on it",
            "find the farthest thing you can make out and decide who lives there",
        )

        private fun tasksAt(kind: InterestKind?): List<String> = when (kind) {
            null -> emptyList()
            InterestKind.ARTWORK, InterestKind.MONUMENT, InterestKind.HISTORIC_VEHICLE -> figures
            InterestKind.FOUNTAIN -> fountains
            InterestKind.PARK, InterestKind.GARDEN, InterestKind.NATURE_RESERVE -> greenery
            InterestKind.SQUARE, InterestKind.MARKET -> squares
            InterestKind.BEACH, InterestKind.PIER, InterestKind.MARINA, InterestKind.CAPE, InterestKind.LAKE,
            InterestKind.LIGHTHOUSE, InterestKind.BRIDGE, InterestKind.HISTORIC_SHIP -> waters
            InterestKind.CASTLE, InterestKind.CITY_GATE, InterestKind.RUINS, InterestKind.TOWER, InterestKind.MILL -> oldWalls
            InterestKind.VIEWPOINT, InterestKind.HILLTOP -> views
            InterestKind.MUSEUM, InterestKind.THEATRE, InterestKind.CINEMA, InterestKind.LIBRARY, InterestKind.UNIVERSITY,
            InterestKind.BOOKSHOP, InterestKind.CAFE, InterestKind.RAILWAY_STATION, InterestKind.STADIUM,
            InterestKind.ZOO, InterestKind.OBSERVATORY -> buildings
        }

        /** One task for a place of this kind; null when it has none of its own. */
        fun taskAt(kind: InterestKind?, random: Random = Random.Default): String? = tasksAt(kind).randomOrNull(random)

        /** Leaves out what is in [recent], newest first, as long as there is still something to choose from. */
        fun random(
            light: WalkLight = WalkLight.DAYLIGHT,
            random: Random = Random.Default,
            recent: List<String> = emptyList(),
            stops: List<InterestKind?> = listOf(null, null, null),
        ): StorySeed {
            fun List<String>.fresh(minChoices: Int = MIN_CHOICES): List<String> {
                val used = recent.filter { it in this }.distinct()
                return this - used.take((size - minChoices).coerceAtLeast(0)).toSet()
            }
            val general = anywhere.filter { light == WalkLight.DAYLIGHT || it !in DAYLIGHT_TASKS }
                .fresh().shuffled(random).toMutableList()
            val generalAt = stops.indices.random(random)
            val tasks = mutableListOf<String>()
            stops.forEachIndexed { index, kind ->
                // Three sculptures in a row still get three different tasks.
                val own = if (index == generalAt) emptyList() else tasksAt(kind).fresh(MIN_OWN_CHOICES) - tasks.toSet()
                tasks += own.randomOrNull(random) ?: general.removeAt(0)
            }
            return StorySeed(genre = genres.fresh().random(random), hook = hooks.fresh().random(random), taskStyles = tasks)
        }

        private const val MIN_CHOICES = 5
        private const val MIN_OWN_CHOICES = 2
    }
}
