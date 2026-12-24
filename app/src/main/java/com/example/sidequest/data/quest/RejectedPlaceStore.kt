package com.example.sidequest.data.quest

import android.content.Context
import androidx.core.content.edit

/** Stops the player couldn't reach in the current adventure, so the app never offers them again. */
internal class RejectedPlaceStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("sidequest_rejected_places", Context.MODE_PRIVATE)

    fun read(questId: String): Set<String> =
        if (prefs.getString(QUEST, null) == questId) prefs.getStringSet(PLACES, null).orEmpty().toSet() else emptySet()

    fun add(questId: String, placeId: String) {
        val places = read(questId) + placeId
        prefs.edit {
            putString(QUEST, questId)
            putStringSet(PLACES, places)
        }
    }

    fun discard(questId: String) {
        if (prefs.getString(QUEST, null) == questId) prefs.edit { clear() }
    }

    private companion object {
        const val QUEST = "quest"
        const val PLACES = "places"
    }
}
