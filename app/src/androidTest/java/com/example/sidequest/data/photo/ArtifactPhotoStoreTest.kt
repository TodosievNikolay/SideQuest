package com.example.sidequest.data.photo

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class ArtifactPhotoStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val resolver = context.contentResolver
    private val store = ArtifactPhotoStore(context)
    private val sourceUris = mutableListOf<Uri>()
    private val artifactPaths = mutableListOf<String>()
    private val sentinelFiles = mutableListOf<File>()

    @Before
    fun requireScopedMediaStore() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
    }

    @After
    fun removeOnlyTestOwnedData(): Unit = runBlocking {
        artifactPaths.forEach { store.delete(it) }
        sourceUris.forEach { resolver.delete(it, null, null) }
        sentinelFiles.forEach(File::delete)
    }

    @Test
    fun keepsOnlyTheResizedCopyOfAPhotoTakenWithTheCamera(): Unit = runBlocking {
        val captures = File(context.cacheDir, "camera")
        val abandoned = store.newCapture()
        val capture = store.newCapture()
        assertEquals(listOf(capture.lastPathSegment), writeCapture(capture).let { captures.list()!!.toList() })
        assertFalse(abandoned == capture)

        val artifact = store.prepare(capture, 1).also { artifactPaths += it.relativePath }
        store.discardCapture(capture)

        assertEquals(0, captures.list()!!.size)
        assertNotNull(store.loadBitmap(artifact.relativePath))
    }

    @Test
    fun discardingACaptureLeavesAGalleryPhotoAlone(): Unit = runBlocking {
        val source = newSource()
        writeCapture(source)

        store.discardCapture(source)

        resolver.openInputStream(source)!!.use { assertTrue(it.read() >= 0) }
    }

    private fun writeCapture(target: Uri) {
        val bitmap = Bitmap.createBitmap(1_600, 1_200, Bitmap.Config.ARGB_8888)
        try {
            resolver.openOutputStream(target, "w")!!.use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it))
            }
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun preparesOrientedBoundedJpegWithoutLocationMetadataAndReloadsIt(): Unit = runBlocking {
        val source = newSource()
        val bitmap = Bitmap.createBitmap(2_400, 1_200, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            canvas.drawRect(0f, 0f, 1_200f, 1_200f, Paint().apply { color = Color.BLUE })
            canvas.drawRect(1_200f, 0f, 2_400f, 1_200f, Paint().apply { color = Color.GREEN })
            resolver.openOutputStream(source, "w")!!.use { output ->
                assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output))
            }
        } finally {
            bitmap.recycle()
        }
        resolver.openFileDescriptor(source, "rw")!!.use { descriptor ->
            ExifInterface(descriptor.fileDescriptor).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                // Synthetic coordinates are fixture metadata, never a user's location.
                setAttribute(ExifInterface.TAG_GPS_LATITUDE, "10/1,0/1,0/1")
                setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
                setAttribute(ExifInterface.TAG_GPS_LONGITUDE, "20/1,0/1,0/1")
                setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, "E")
                saveAttributes()
            }
        }
        resolver.openInputStream(source)!!.use { input ->
            val sourceExif = ExifInterface(input)
            assertNotNull(sourceExif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
            assertEquals(ExifInterface.ORIENTATION_ROTATE_90,
                sourceExif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0))
        }

        val artifact = store.prepare(source, chapterIndex = 1)
        artifactPaths += artifact.relativePath
        val saved = File(context.filesDir, artifact.relativePath)
        assertTrue(saved.isFile)
        assertTrue(saved.length() > 0)
        assertEquals("artifacts/${artifact.id}.jpg", artifact.relativePath)
        assertEquals(1, artifact.chapterIndex)
        assertTrue(artifact.createdAtEpochMillis > 0)
        assertNull(artifact.analysis)
        assertNull(artifact.inferenceSource)
        saved.inputStream().use { input ->
            assertEquals(0xff, input.read())
            assertEquals(0xd8, input.read())
        }
        val savedExif = ExifInterface(saved.path)
        assertNull(savedExif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertNull(savedExif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
        assertTrue(savedExif.getAttributeInt(ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL) in listOf(
            ExifInterface.ORIENTATION_UNDEFINED, ExifInterface.ORIENTATION_NORMAL,
        ))

        // A fresh store proves the bitmap is loaded from its persisted private file.
        val reloadedStore = ArtifactPhotoStore(context)
        val reloaded = assertNotNullBitmap(reloadedStore.loadBitmap(artifact.relativePath))
        try {
            assertTrue("EXIF rotation must be applied to the pixels.", reloaded.height > reloaded.width)
            assertTrue(reloaded.width in 1..ArtifactPhotoStore.MAX_SIDE)
            assertTrue(reloaded.height in 1..ArtifactPhotoStore.MAX_SIDE)
        } finally {
            reloaded.recycle()
        }
        reloadedStore.delete(artifact.relativePath)
        assertFalse(saved.exists())
        assertNull(reloadedStore.loadBitmap(artifact.relativePath))
    }

    @Test
    fun corruptAndOversizedSourcesLeaveNoPartialPrivatePhotos(): Unit = runBlocking {
        val before = privatePhotoNames()
        val corrupt = newSource()
        resolver.openOutputStream(corrupt, "w")!!.use { it.write("Not an image".toByteArray()) }
        expectFailure(IOException::class.java) { store.prepare(corrupt, chapterIndex = 0) }
        assertEquals(before, privatePhotoNames())

        val oversized = newSource()
        resolver.openOutputStream(oversized, "w")!!.use { output ->
            val chunk = ByteArray(64 * 1_024)
            repeat(256) { output.write(chunk) }
            output.write(1) // The input limit is 16 MiB, including invalid image payloads.
        }
        expectFailure(IOException::class.java) { store.prepare(oversized, chapterIndex = 0) }
        assertEquals(before, privatePhotoNames())
    }

    @Test
    fun refusesTraversalAndNonPickerReferencesWithoutTouchingOtherFiles(): Unit = runBlocking {
        val sentinel = File(context.cacheDir, "photo-store-sentinel-${UUID.randomUUID()}.txt")
        sentinelFiles += sentinel
        sentinel.writeText("Keep this test-owned sentinel intact.")
        val invalidPaths = listOf(
            "../cache/${sentinel.name}",
            "artifacts/../${sentinel.name}",
            sentinel.absolutePath,
            "artifacts/not-a-photo.jpg",
        )
        invalidPaths.forEach { path ->
            expectFailure(IllegalArgumentException::class.java) { store.loadBitmap(path) }
            expectFailure(IllegalArgumentException::class.java) { store.delete(path) }
        }
        expectFailure(IllegalArgumentException::class.java) {
            store.prepare(Uri.fromFile(sentinel), chapterIndex = 0)
        }
        assertEquals("Keep this test-owned sentinel intact.", sentinel.readText())
        assertNull(store.loadBitmap("artifacts/${UUID.randomUUID()}.jpg"))
    }

    private fun newSource(): Uri {
        check(Build.VERSION.SDK_INT >= 29)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "sidequest-store-test-${UUID.randomUUID()}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SideQuestStoreTests")
            // The importing app owns this unpublished row; it need not appear in the user's picker.
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        return checkNotNull(resolver.insert(
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values,
        )).also(sourceUris::add)
    }

    private fun privatePhotoNames(): Set<String> =
        File(context.filesDir, "artifacts").list()?.toSet().orEmpty()

    private fun assertNotNullBitmap(bitmap: Bitmap?): Bitmap {
        assertNotNull(bitmap)
        return checkNotNull(bitmap)
    }

    private suspend fun expectFailure(type: Class<out Exception>, operation: suspend () -> Any?) {
        try {
            operation()
        } catch (error: Exception) {
            assertTrue("Expected ${type.simpleName}, got ${error.javaClass.simpleName}.", type.isInstance(error))
            return
        }
        fail("Expected ${type.simpleName}.")
    }
}
