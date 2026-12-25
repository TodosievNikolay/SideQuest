package com.example.sidequest.data.ai

import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.QuestProgress
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.InvalidAdventureResponseException
import com.example.sidequest.domain.adventure.InterestKind
import com.example.sidequest.domain.adventure.WalkLight
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdventureGenerationAttemptsTest {
    @Test(timeout = 5_000)
    fun silentPrimaryIsJoinedByTheBackupAndCancelledOnceThatAnswers() = runBlocking {
        val attempts = mutableListOf<Triple<String, Long, String>>()
        var primaryCancelled = false
        val result = requestAdventureWithFallback(PROMPT, backupAfterMillis = 25, timeoutMillis = 2_000) {
            modelName, timeoutMillis, prompt ->
            attempts += Triple(modelName, timeoutMillis, prompt)
            if (modelName == PRIMARY_ADVENTURE_MODEL) {
                try {
                    awaitCancellation()
                } finally {
                    primaryCancelled = true
                }
            }
            adventure
        }

        assertSame(adventure, result)
        assertTrue(primaryCancelled)
        assertEquals(
            listOf(
                Triple(PRIMARY_ADVENTURE_MODEL, 2_000L, PROMPT),
                Triple(BACKUP_ADVENTURE_MODEL, 2_000L, PROMPT),
            ),
            attempts,
        )
    }

    @Test(timeout = 5_000)
    fun slowPrimaryStillWinsWhenTheBackupIsSlowerOrFails() = runBlocking {
        listOf<suspend () -> Adventure>(
            { awaitCancellation() },
            { throw InvalidAdventureResponseException("Missing chapter") },
        ).forEach { backup ->
            val result = requestAdventureWithFallback(PROMPT, backupAfterMillis = 25, timeoutMillis = 2_000) { modelName, _, _ ->
                if (modelName == BACKUP_ADVENTURE_MODEL) return@requestAdventureWithFallback backup()
                delay(150)
                adventure
            }
            assertSame(adventure, result)
        }
    }

    @Test(timeout = 5_000)
    fun aShortQuestionGoesToTheQuickModelFirst() = runBlocking {
        val models = mutableListOf<String>()
        val answer = requestAdventureWithFallback(
            PROMPT, backupAfterMillis = 25, timeoutMillis = 2_000, models = QUICK_QUESTION_MODELS,
        ) { modelName, _, _ ->
            models += modelName
            if (modelName == BACKUP_ADVENTURE_MODEL) awaitCancellation()
            "answer"
        }

        assertEquals("answer", answer)
        assertEquals(listOf(BACKUP_ADVENTURE_MODEL, PRIMARY_ADVENTURE_MODEL), models)
    }

    @Test(timeout = 5_000)
    fun quickPrimaryNeverStartsTheBackup() = runBlocking {
        val models = mutableListOf<String>()
        val result = requestAdventureWithFallback(PROMPT) { modelName, _, _ ->
            models += modelName
            adventure
        }

        assertSame(adventure, result)
        assertEquals(listOf(PRIMARY_ADVENTURE_MODEL), models)
    }

    @Test(timeout = 5_000)
    fun twoFailuresReportTheOneThatIsNotATimeout() {
        listOf(PRIMARY_ADVENTURE_MODEL, BACKUP_ADVENTURE_MODEL).forEach { offlineModel ->
            assertThrows(UnknownHostException::class.java) {
                runBlocking {
                    requestAdventureWithFallback<Adventure>(PROMPT, backupAfterMillis = 25, timeoutMillis = 150) {
                        modelName, _, _ ->
                        if (modelName != offlineModel) awaitCancellation()
                        delay(50)
                        throw UnknownHostException("Offline")
                    }
                }
            }
        }
    }

    @Test(timeout = 5_000)
    fun callerCancellationStopsAfterThePrimaryModel() = runBlocking {
        val models = mutableListOf<String>()
        val started = CompletableDeferred<Unit>()
        val generation = launch {
            requestAdventureWithFallback(PROMPT) { modelName, _, _ ->
                models += modelName
                started.complete(Unit)
                awaitCancellation()
            }
        }

        started.await()
        generation.cancelAndJoin()

        assertTrue(generation.isCancelled)
        assertEquals(listOf(PRIMARY_ADVENTURE_MODEL), models)
    }

    @Test
    fun networkErrorIsPropagatedWithoutSwitchingModels() {
        val failure = UnknownHostException("Offline")
        val models = mutableListOf<String>()
        val actual = assertThrows(UnknownHostException::class.java) {
            runBlocking {
                requestAdventureWithFallback(PROMPT) { modelName, _, _ ->
                    models += modelName
                    throw failure
                }
            }
        }

        assertEquals(failure.javaClass, actual.javaClass)
        assertEquals(failure.message, actual.message)
        assertEquals(listOf(PRIMARY_ADVENTURE_MODEL), models)
    }

    @Test(timeout = 5_000)
    fun wrappedSocketTimeoutSwitchesModelsAndTheDeadlineEndsTheRequest() {
        val models = mutableListOf<String>()
        val failure = assertThrows(AdventureGenerationTimeoutException::class.java) {
            runBlocking {
                requestAdventureWithFallback(PROMPT, backupAfterMillis = 1_000, timeoutMillis = 25) {
                    modelName, _, _ ->
                    models += modelName
                    if (modelName == PRIMARY_ADVENTURE_MODEL) {
                        throw IOException("Transport error", SocketTimeoutException("Read timed out"))
                    }
                    awaitCancellation()
                }
            }
        }

        assertTrue(failure.isAdventureGenerationTimeout())
        assertEquals(listOf(PRIMARY_ADVENTURE_MODEL, BACKUP_ADVENTURE_MODEL), models)
    }

    @Test(timeout = 5_000)
    fun invalidResponseAddsGuidanceToTheBackupPrompt() = runBlocking {
        val attempts = mutableListOf<Pair<String, String>>()
        val result = requestAdventureWithFallback(PROMPT) { modelName, _, prompt ->
            attempts += modelName to prompt
            if (modelName == PRIMARY_ADVENTURE_MODEL) throw InvalidAdventureResponseException("Missing chapter")
            adventure
        }

        assertSame(adventure, result)
        assertEquals(listOf(PRIMARY_ADVENTURE_MODEL, BACKUP_ADVENTURE_MODEL), attempts.map { it.first })
        assertEquals(PROMPT, attempts[0].second)
        assertTrue(attempts[1].second.startsWith("$PROMPT\n"))
        assertTrue(attempts[1].second.length > PROMPT.length + 1)
    }

    @Test(timeout = 5_000)
    fun backupGetsOneMoreChanceAfterAnInvalidStory() {
        val overload = IOException("Transport error", SocketTimeoutException("Read timed out"))
        listOf(1 to false, 2 to true).forEach { (invalidStories, fails) ->
            val attempts = mutableListOf<Pair<String, String>>()
            val result = runBlocking {
                runCatching {
                    requestAdventureWithFallback(PROMPT) { modelName, _, prompt ->
                        attempts += modelName to prompt
                        if (modelName == PRIMARY_ADVENTURE_MODEL) throw overload
                        if (attempts.size <= 1 + invalidStories) throw InvalidAdventureResponseException("Mixed alphabets")
                        adventure
                    }
                }
            }

            assertEquals(fails, result.exceptionOrNull() is InvalidAdventureResponseException)
            assertEquals(!fails, result.getOrNull() == adventure)
            assertEquals(
                listOf(PRIMARY_ADVENTURE_MODEL, BACKUP_ADVENTURE_MODEL, BACKUP_ADVENTURE_MODEL),
                attempts.map { it.first },
            )
            assertEquals(PROMPT, attempts[1].second)
            assertTrue(attempts[2].second.startsWith("$PROMPT\n"))
        }
    }

    @Test(timeout = 5_000)
    fun repeatedBackupStaysWithinTheWholeWait() {
        val limits = mutableListOf<Long>()
        val failure = assertThrows(InvalidAdventureResponseException::class.java) {
            runBlocking {
                requestAdventureWithFallback<Adventure>(PROMPT, backupAfterMillis = 100, timeoutMillis = 400) { _, limit, _ ->
                    limits += limit
                    if (limits.size == 3) awaitCancellation()
                    if (limits.size == 2) delay(300)
                    throw InvalidAdventureResponseException("Missing chapter")
                }
            }
        }

        assertEquals("Missing chapter", failure.message)
        assertEquals(listOf(400L, 400L), limits.take(2))
        assertTrue("The last attempt got ${limits[2]} ms.", limits[2] in 1..200)
    }

    @Test
    fun asksToLeaveOutPlaceNamesInAnotherAlphabet() {
        assertEquals("", languageHint("English", listOf("Hretska Square", "Plac Wolności", "Park 2")))
        assertTrue("Never copy" in languageHint("English", listOf("City Garden", "Рибна площа")))
        assertTrue("Never copy" in languageHint("English", listOf("Πλατεία Συντάγματος")))
        assertFalse("Never copy" in languageHint("Russian", listOf("Рибна площа")))
    }

    @Test
    fun afterDarkNoTaskNeedsTheSunOrAHiddenCorner() {
        fun styles(light: WalkLight) = (0..200).flatMap { StorySeed.random(light, Random(it)).taskStyles }.toSet()

        assertEquals(StorySeed.DAYLIGHT_TASKS, styles(WalkLight.DAYLIGHT) - styles(WalkLight.DARK))
        assertEquals(styles(WalkLight.DARK), styles(WalkLight.TWILIGHT))
    }

    @Test
    fun storyIdeasComeBackOnlyAfterAWhile() {
        for (light in WalkLight.entries) repeat(20) { round ->
            var saved = emptyList<String>()
            val ideas = StoryIdeas(load = { saved }, save = { saved = it })
            val random = Random(round)
            val stories = List(30) { ideas.next(light, listOf(null, null, null), random).also(ideas::used) }
            stories.windowed(12) { latest ->
                assertEquals(latest.size, latest.map { it.genre }.toSet().size)
                assertEquals(latest.size, latest.map { it.hook }.toSet().size)
            }
            stories.zipWithNext { a, b -> assertTrue((a.taskStyles intersect b.taskStyles.toSet()).isEmpty()) }
            assertTrue("The memory grew to ${saved.size}.", saved.size <= 75)
        }
        // Ideas that an update removed don't get in the way.
        assertEquals(3, StorySeed.random(recent = List(75) { "old idea $it" }).taskStyles.size)
    }

    @Test
    fun aStopOfAnotherKindGetsATaskOfItsOwn() {
        fun place(category: String) = QuestPlace("node:$category", "Name", category, 50.0, 20.0, "https://www.openstreetmap.org/node/1")
        val chapter = AdventureChapter("Title", "Task", "Result", "Reason", place(QuestPlace.FOUNTAIN_CATEGORY))
        val quest = QuestProgress(Adventure("id", "Title", "Intro", 60, 0, listOf(chapter, chapter, chapter)), 0)
        assertNull(quest.taskStyleFor(place(QuestPlace.FOUNTAIN_CATEGORY)))
        assertNull(quest.taskStyleFor(place(QuestPlace.SETTLEMENT_AREA_CATEGORY)))
        val inThePark = (0..50).mapNotNull { quest.taskStyleFor(place(QuestPlace.PARK_CATEGORY)) }.toSet()
        assertTrue(inThePark.size > 1)
        assertTrue(inThePark.none { "fountain" in it })
    }

    @Test
    fun everyPlaceGetsATaskThatFitsIt() {
        val general = (0..300).flatMap { StorySeed.random(random = Random(it)).taskStyles }.toSet()
        for (kind in InterestKind.entries) repeat(40) { round ->
            var saved = emptyList<String>()
            val ideas = StoryIdeas(load = { saved }, save = { saved = it })
            repeat(6) {
                val tasks = ideas.next(WalkLight.DARK, listOf(kind, kind, kind), Random(round * 10 + it)).also(ideas::used).taskStyles
                // Two tasks belong to the kind of place, one fits anywhere, and none comes twice in a story.
                assertEquals("$kind: $tasks", 3, tasks.toSet().size)
                assertEquals("$kind: $tasks", 1, tasks.count { task -> task in general })
            }
        }
        // Different kinds of places don't share their own tasks.
        fun own(kind: InterestKind) = (0..200).flatMap { StorySeed.random(random = Random(it), stops = listOf(kind, kind, kind)).taskStyles }.toSet() - general
        assertTrue((own(InterestKind.SQUARE) intersect own(InterestKind.FOUNTAIN)).isEmpty())
        assertTrue(own(InterestKind.ARTWORK).size >= 5)
    }

    @Test
    fun recognizesBothOverloadMessages() {
        assertTrue(isBusyMessage("This model is currently experiencing high demand. Spikes in demand are usually temporary."))
        assertTrue(isBusyMessage("Gemini Developer API is overloaded. Please try again later."))
        assertFalse(isBusyMessage("API key not valid. Please pass a valid API key."))
        assertFalse(isBusyMessage(null))
    }

    private val adventure = Adventure(
        id = "quest",
        title = "Hidden Repeats",
        introduction = "Look for three clues on a walk.",
        estimatedDurationMinutes = 30,
        estimatedCostPln = 0,
        chapters = (1..3).map { number ->
            AdventureChapter(
                title = "Clue $number",
                mission = "Find detail $number.",
                completionCriteria = "Record detail $number.",
                storyContext = "This detail adds to the pattern.",
            )
        },
    )

    private companion object {
        const val PROMPT = "Write an adventure about architecture."
    }
}
