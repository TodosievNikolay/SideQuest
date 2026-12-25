package com.example.sidequest.feature.quest

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.core.content.ContextCompat
import com.example.sidequest.domain.adventure.Adventure
import com.example.sidequest.domain.adventure.AdventureChapter
import com.example.sidequest.domain.adventure.QuestProgress
import com.example.sidequest.domain.adventure.StoryScript
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class NarrationStatus { IDLE, PREPARING, SPEAKING, ENGINE_UNAVAILABLE, VOICE_MISSING, FAILED }

/** What the narrator is doing, and for which piece of text ([key]). */
data class NarrationState(val key: String? = null, val status: NarrationStatus = NarrationStatus.IDLE) {
    fun isPlaying(forKey: String): Boolean =
        key == forKey && (status == NarrationStatus.PREPARING || status == NarrationStatus.SPEAKING)
}

/**
 * Reads chapter text aloud with the phone's text-to-speech engine, preferring an installed offline voice.
 * Without one the engine may use an online voice (Google's sends the text to its servers), which the
 * privacy policy states. The engine is created on the first request, not before. Call from the main thread.
 */
class StoryNarrator(context: Context) {
    private val appContext = context.applicationContext
    private val mutableState = MutableStateFlow(NarrationState())
    val state: StateFlow<NarrationState> = mutableState.asStateFlow()

    private var engine: TextToSpeech? = null
    private var engineReady = false
    private var pending: Narration? = null

    // Read by the engine's callback thread.
    @Volatile private var lastUtteranceId: String? = null

    private class Narration(val key: String, val parts: List<String>, val locale: Locale)

    fun speak(key: String, parts: List<String>, locale: Locale) {
        val narration = Narration(key, parts.map(String::trim).filter(String::isNotEmpty), locale)
        if (narration.parts.isEmpty()) return
        mutableState.value = NarrationState(key, NarrationStatus.PREPARING)
        val current = engine
        when {
            current == null -> {
                pending = narration
                // Without an engine the result arrives inside the constructor, before `engine` is set;
                // posting it keeps the handling on the main thread and after the assignment.
                val mainExecutor = ContextCompat.getMainExecutor(appContext)
                var created: TextToSpeech? = null
                created = TextToSpeech(appContext) { status ->
                    mainExecutor.execute { onEngineInitialized(created, status) }
                }
                engine = created
            }
            !engineReady -> pending = narration
            else -> start(current, narration)
        }
    }

    fun stop() {
        pending = null
        lastUtteranceId = null
        if (engineReady) engine?.stop()
        mutableState.value = NarrationState()
    }

    fun shutdown() {
        stop()
        engine?.shutdown()
        engine = null
        engineReady = false
    }

    private fun onEngineInitialized(initialized: TextToSpeech?, status: Int) {
        // Ignore a late result from an engine that was already shut down and replaced.
        val current = engine
        if (current == null || current !== initialized) return
        if (status != TextToSpeech.SUCCESS) {
            engine = null
            current.shutdown()
            val key = pending?.key
            pending = null
            if (key != null) mutableState.value = NarrationState(key, NarrationStatus.ENGINE_UNAVAILABLE)
            return
        }
        engineReady = true
        current.setOnUtteranceProgressListener(progressListener)
        pending?.let { narration ->
            pending = null
            start(current, narration)
        }
    }

    private fun start(engine: TextToSpeech, narration: Narration) {
        val language = engine.setLanguage(narration.locale)
        if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.stop()
            lastUtteranceId = null
            mutableState.value = NarrationState(narration.key, NarrationStatus.VOICE_MISSING)
            return
        }
        // Works offline and keeps the text on the phone whenever the language's voice is installed.
        offlineVoice(engine, narration.locale)?.let { engine.voice = it }
        val chunks = narration.parts.flatMap { it.chunked(TextToSpeech.getMaxSpeechInputLength()) }
        lastUtteranceId = utteranceId(narration.key, chunks.lastIndex)
        chunks.forEachIndexed { index, chunk ->
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            if (engine.speak(chunk, queueMode, null, utteranceId(narration.key, index)) == TextToSpeech.ERROR) {
                engine.stop()
                lastUtteranceId = null
                mutableState.value = NarrationState(narration.key, NarrationStatus.ENGINE_UNAVAILABLE)
                return
            }
        }
    }

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String) {
            val key = keyOf(utteranceId)
            mutableState.update { if (it.key == key && it.status == NarrationStatus.PREPARING) it.copy(status = NarrationStatus.SPEAKING) else it }
        }

        override fun onDone(utteranceId: String) {
            if (utteranceId == lastUtteranceId) finish(keyOf(utteranceId))
        }

        // E.g. an online-only voice without a connection: tell the player instead of going silent.
        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String) {
            fail(keyOf(utteranceId))
        }

        override fun onError(utteranceId: String, errorCode: Int) {
            fail(keyOf(utteranceId))
        }
    }

    private fun finish(key: String) {
        mutableState.update { if (it.key == key && it.status != NarrationStatus.IDLE) NarrationState() else it }
    }

    private fun fail(key: String) {
        if (lastUtteranceId?.let(::keyOf) == key) lastUtteranceId = null
        mutableState.update { if (it.isPlaying(key)) NarrationState(key, NarrationStatus.FAILED) else it }
    }

    /** An installed voice that needs no connection, preferring the exact regional variant, then quality. */
    private fun offlineVoice(engine: TextToSpeech, locale: Locale): Voice? =
        engine.voices.orEmpty()
            .filter { voice ->
                voice.locale.language == locale.language && !voice.isNetworkConnectionRequired &&
                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voice.features.orEmpty()
            }
            .maxWithOrNull(compareBy({ it.locale == locale }, { it.locale.country == locale.country }, { it.quality }))

    private fun utteranceId(key: String, index: Int) = "$key#$index"

    private fun keyOf(utteranceId: String) = utteranceId.substringBeforeLast('#')
}

/**
 * The text read for a chapter: the adventure's introduction before the first one, its story and task, and then what
 * is really known about the place.
 */
internal fun chapterNarration(quest: QuestProgress, chapterIndex: Int): List<String> {
    // The ending follows the last chapter.
    if (chapterIndex == quest.adventure.chapters.size) return listOfNotNull(quest.epilogue)
    val chapter: AdventureChapter = quest.adventure.chapters.getOrNull(chapterIndex) ?: return emptyList()
    return buildList {
        if (chapterIndex == 0) add(quest.adventure.introduction)
        add(chapter.title)
        chapter.storyContext?.let(::add)
        add(chapter.mission)
        add(chapter.completionCriteria)
        chapter.place?.fact?.let(::add)
    }.map(String::trim).filter(String::isNotEmpty)
}

/** Adventures are written in English or Russian; prefer the phone's own variant of that language. */
internal fun narrationLocale(
    texts: List<String>,
    deviceLocale: Locale = Locale.getDefault(),
    adventure: Adventure? = null,
): Locale {
    val script = adventure?.let { StoryScript.dominant(it) } ?: StoryScript.dominant(texts)
    val language = if (script == StoryScript.Script.CYRILLIC) "ru" else "en"
    return if (deviceLocale.language == language) deviceLocale else Locale.forLanguageTag(language)
}

/** Identifies one chapter's narration, so the screen can tell whether it is the one being read. */
internal fun narrationKey(adventureId: String, chapterIndex: Int): String = "$adventureId:$chapterIndex"
