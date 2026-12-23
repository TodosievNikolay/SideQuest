package com.example.sidequest.data.quest

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sidequest.domain.adventure.DiscoveryChoice
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DiscoveryDraftStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "draft-test-${UUID.randomUUID()}"
    private val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val store = DiscoveryDraftStore(prefs)

    @After
    fun cleanUp() {
        context.deleteSharedPreferences(name)
    }

    @Test
    fun restoresEditedNoteAndDirectionOnlyForTheCurrentChapter() {
        store.save("active", 1, DiscoveryDraft("Original"))
        val edited = DiscoveryDraft("  Синяя арка\nи знак 🔎", DiscoveryChoice.CONNECT)
        store.save("active", 1, edited)

        val reopened = DiscoveryDraftStore(prefs)
        assertEquals(edited, reopened.read("active", 1))
        assertEquals(DiscoveryDraft(), reopened.read("active", 2))
        assertEquals(DiscoveryDraft(), reopened.read("other", 1))
        reopened.discard("other")
        reopened.discard("active", 0)
        assertEquals(edited, reopened.read("active", 1))
        reopened.discard("active", 1)
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun remembersDirectionWithoutANoteAndRemovesDiscardedDrafts() {
        val direction = DiscoveryDraft(choice = DiscoveryChoice.EXAMINE)
        store.save("active", 0, direction)
        assertEquals(direction, store.read("active", 0))
        store.save("active", 0, DiscoveryDraft())
        assertTrue(prefs.all.isEmpty())
        store.save("active", 0, DiscoveryDraft("Blue spiral on a sign"))
        store.discard("active")
        assertTrue(prefs.all.isEmpty())
    }
}
