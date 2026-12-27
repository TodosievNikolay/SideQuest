package com.example.sidequest.data.photo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.sidequest.domain.adventure.PlacePhoto
import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlacePhotoStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val downloads = mutableListOf<String>()
    private val online = PlacePhotoStore(context) { downloads += it; PIXEL }
    private val offline = PlacePhotoStore(context) { throw IOException() }

    private fun photo(name: String) =
        PlacePhoto("https://thumb.wikimedia.org/$name", "https://commons.wikimedia.org/wiki/$name", "Jan, CC BY 4.0")

    @Test
    fun aPreparedPhotoIsThereWithoutInternet() = runBlocking {
        assertNull(offline.load(photo("a.jpg")))
        online.prepare(listOf(photo("a.jpg"), photo("b.jpg")))
        assertNotNull(offline.load(photo("a.jpg")))
        assertNotNull(offline.load(photo("b.jpg")))
        assertNull(offline.load(photo("c.jpg")))
    }

    @Test
    fun aPhotoWantedTwiceIsDownloadedOnce() = runBlocking {
        val photo = photo("twice.jpg")
        assertTrue(List(4) { async { online.load(photo) } }.awaitAll().all { it != null })
        assertEquals(listOf(photo.url), downloads)
    }

    @Test
    fun oneFailureDoesNotStopTheOthers() = runBlocking {
        val shaky = PlacePhotoStore(context) { if ("bad" in it) throw IOException() else PIXEL }
        shaky.prepare(listOf(photo("bad.jpg"), photo("good.jpg")))
        assertNull(offline.load(photo("bad.jpg")))
        assertNotNull(offline.load(photo("good.jpg")))
    }

    @Test
    fun theOldestPhotosMakeRoomForNewOnes() = runBlocking {
        val photos = (0..PlacePhotoStore.MAX_PHOTOS).map { photo("many$it.jpg") }
        photos.dropLast(1).forEachIndexed { index, photo ->
            online.prepare(listOf(photo))
            online.fileOf(photo).setLastModified(1_000_000L + index * 10_000L)
        }
        // Looking at the oldest one keeps it, so the second oldest has to go.
        online.load(photos.first())
        online.prepare(listOf(photos.last()))
        assertNotNull(offline.load(photos.first()))
        assertNull(offline.load(photos[1]))
        assertNotNull(offline.load(photos.last()))
        assertEquals(PlacePhotoStore.MAX_PHOTOS, online.fileOf(photos.first()).parentFile?.list()?.size)
    }

    private companion object {
        val PIXEL: ByteArray = Base64.getDecoder()
            .decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==")
    }
}
