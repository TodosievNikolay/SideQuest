package com.example.sidequest.feature.quest

import android.graphics.BitmapFactory
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdventurePostcardAddressTest {
    @Test
    fun anotherAppCanOpenTheSharedPictureByItsAddress() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val uri = AdventurePostcard.save(context, createBitmap(40, 50))
        try {
            assertEquals("image/jpeg", context.contentResolver.getType(uri))
            val picture = context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it) }
            assertEquals(40 to 50, picture.width to picture.height)
        } finally {
            AdventurePostcard.discard(context)
        }
    }
}
