package com.example.sidequest.data.quest

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.sidequest.domain.adventure.DiscoveryChoice

internal data class DiscoveryDraft(val text: String = "", val choice: DiscoveryChoice? = null)

/** There is only one editable chapter. Keep its unfinished note separate from earned discoveries. */
internal class DiscoveryDraftStore(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences("sidequest_discovery_draft", Context.MODE_PRIVATE),
    )

    fun read(questId: String, chapter: Int): DiscoveryDraft {
        if (!matches(questId, chapter)) return DiscoveryDraft()
        val choice = prefs.getString("choice", null)
        return DiscoveryDraft(
            text = prefs.getString("text", null).orEmpty(),
            choice = DiscoveryChoice.entries.firstOrNull { it.name == choice },
        )
    }

    fun save(questId: String, chapter: Int, draft: DiscoveryDraft) {
        if (draft.text.isEmpty() && draft.choice == null) {
            discard(questId, chapter)
            return
        }
        prefs.edit {
            putString("quest", questId)
            putInt("chapter", chapter)
            putString("text", draft.text)
            putString("choice", draft.choice?.name)
        }
    }

    fun discard(questId: String, chapter: Int? = null) {
        if (matches(questId, chapter)) prefs.edit { clear() }
    }

    private fun matches(questId: String, chapter: Int?) =
        prefs.getString("quest", null) == questId && (chapter == null || prefs.getInt("chapter", -1) == chapter)
}
