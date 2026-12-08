package com.example.sidequest.feature.quest

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Uses the device's real text-to-speech engine; it needs one installed (Google's is on Play images). */
@RunWith(AndroidJUnit4::class)
class StoryNarratorTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun readsTextAloudAndReturnsToIdleWhenDone(): Unit = runBlocking {
        val narrator = createNarrator()
        try {
            instrumentation.runOnMainSync { narrator.speak("quest:0", listOf("Find the bench.", "Note its colour."), Locale.US) }
            assertEquals(NarrationStatus.PREPARING, narrator.state.value.status)
            withTimeout(15_000) { narrator.state.first { it.key == "quest:0" && it.status == NarrationStatus.SPEAKING } }
            withTimeout(30_000) { narrator.state.first { it.status == NarrationStatus.IDLE } }
            assertEquals(NarrationState(), narrator.state.value)
        } finally {
            instrumentation.runOnMainSync { narrator.shutdown() }
        }
    }

    @Test
    fun stoppingAndStartingAnotherChapterKeepsOnlyTheNewOne(): Unit = runBlocking {
        val narrator = createNarrator()
        val longText = List(6) { "This sentence keeps the voice busy for a little while." }
        try {
            instrumentation.runOnMainSync { narrator.speak("quest:0", longText, Locale.US) }
            withTimeout(15_000) { narrator.state.first { it.status == NarrationStatus.SPEAKING } }
            instrumentation.runOnMainSync { narrator.stop() }
            assertEquals(NarrationState(), narrator.state.value)

            instrumentation.runOnMainSync { narrator.speak("quest:1", listOf("Listen by the fountain."), Locale.US) }
            withTimeout(15_000) { narrator.state.first { it.key == "quest:1" && it.status == NarrationStatus.SPEAKING } }
            withTimeout(30_000) { narrator.state.first { it.status == NarrationStatus.IDLE } }
        } finally {
            instrumentation.runOnMainSync { narrator.shutdown() }
        }
    }

    @Test
    fun russianStoriesAreReadOrTheMissingVoiceIsReported(): Unit = runBlocking {
        val narrator = createNarrator()
        val text = listOf("Найди самую старую скамейку на площади и запиши её цвет.")
        try {
            instrumentation.runOnMainSync { narrator.speak("quest:0", text, narrationLocale(text)) }
            val outcome = withTimeout(15_000) {
                narrator.state.first {
                    it.status == NarrationStatus.SPEAKING || it.status == NarrationStatus.VOICE_MISSING ||
                        it.status == NarrationStatus.ENGINE_UNAVAILABLE
                }
            }
            android.util.Log.i("StoryNarratorTest", "Russian narration outcome: ${outcome.status}")
            if (outcome.status == NarrationStatus.SPEAKING) {
                withTimeout(30_000) { narrator.state.first { it.status == NarrationStatus.IDLE } }
            } else {
                assertEquals(NarrationState("quest:0", NarrationStatus.VOICE_MISSING), outcome)
            }
        } finally {
            instrumentation.runOnMainSync { narrator.shutdown() }
        }
    }

    private fun createNarrator(): StoryNarrator {
        lateinit var narrator: StoryNarrator
        instrumentation.runOnMainSync { narrator = StoryNarrator(instrumentation.targetContext) }
        return narrator
    }
}
