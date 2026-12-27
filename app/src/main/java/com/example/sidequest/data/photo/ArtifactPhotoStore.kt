package com.example.sidequest.data.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.graphics.scale
import com.example.sidequest.domain.adventure.QuestArtifact
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Owns bounded, metadata-free copies of photos explicitly selected or taken by the player. */
class ArtifactPhotoStore(context: Context) {
    private val application = context.applicationContext
    private val directory = File(application.filesDir, "artifacts")
    private val captures = File(application.cacheDir, "camera")
    private val captureAuthority = "${application.packageName}.photos"

    /** Where the camera app may write one full-size photo. Removes any earlier one that was never attached. */
    fun newCapture(): Uri {
        captures.deleteRecursively()
        if (!captures.mkdirs()) throw IOException("Could not prepare a file for the camera.")
        return FileProvider.getUriForFile(application, captureAuthority, File(captures, "${UUID.randomUUID()}.jpg"))
    }

    /** Deletes a photo from [newCapture]; leaves anything picked from the gallery alone. */
    suspend fun discardCapture(uri: Uri) {
        if (uri.authority != captureAuthority) return
        withContext(Dispatchers.IO) { application.contentResolver.delete(uri, null, null) }
    }

    suspend fun prepare(uri: Uri, chapterIndex: Int): QuestArtifact {
        var createdPath: String? = null
        try {
            return withContext(Dispatchers.IO) {
                require(chapterIndex in 0..2)
                require(uri.scheme == "content") { "Select a photo through the system picker." }
                val bytes = application.contentResolver.openInputStream(uri)?.use { input ->
                    val output = PhotoBuffer()
                    val buffer = ByteArray(16_384)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (output.size() + count > MAX_INPUT_BYTES) throw IOException("Photo is too large.")
                        output.write(buffer, 0, count)
                    }
                    output.view()
                } ?: throw IOException("Could not read the selected photo.")
                currentCoroutineContext().ensureActive()
                val bitmap = decodePhoto(bytes)
                val id = UUID.randomUUID().toString()
                val relativePath = "artifacts/$id.jpg"
                val target = resolve(relativePath)
                createdPath = relativePath
                try {
                    if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Could not store the photo.")
                    target.outputStream().use { output ->
                        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output)) {
                            throw IOException("Could not prepare the selected photo.")
                        }
                    }
                    currentCoroutineContext().ensureActive()
                    QuestArtifact(id, chapterIndex, relativePath, createdAtEpochMillis = System.currentTimeMillis())
                } catch (error: Exception) {
                    target.delete()
                    throw error
                } finally {
                    bitmap.recycle()
                }
            }
        } catch (error: Exception) {
            val orphan = createdPath
            if (orphan != null) withContext(NonCancellable + Dispatchers.IO) { resolve(orphan).delete() }
            throw error
        }
    }

    suspend fun loadBitmap(relativePath: String, small: Boolean = false): Bitmap? = withContext(Dispatchers.IO) {
        val file = resolve(relativePath)
        if (!file.isFile || file.length() > MAX_INPUT_BYTES) return@withContext null
        BitmapFactory.decodeFile(file.path, if (small) smallPhotoOptions() else null)
    }

    suspend fun delete(relativePath: String) = withContext(Dispatchers.IO) {
        resolve(relativePath).delete()
        Unit
    }

    private fun resolve(relativePath: String): File {
        require(PHOTO_PATH.matches(relativePath)) { "Invalid stored photo reference." }
        val file = File(application.filesDir, relativePath).canonicalFile
        require(file.parentFile == directory.canonicalFile) { "Invalid stored photo directory." }
        return file
    }

    // Avoid copying up to 16 MiB just before allocating the decoded bitmap on a low-memory phone.
    private class PhotoBuffer : ByteArrayOutputStream(16_384) {
        fun view(): ByteBuffer = ByteBuffer.wrap(buf, 0, count)
    }

    private fun decodePhoto(bytes: ByteBuffer): Bitmap {
        val bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(bytes)) { decoder, info, _ ->
                checkDimensions(info.size.width, info.size.height)
                val scale = minOf(1.0, MAX_SIDE.toDouble() / max(info.size.width, info.size.height))
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1),
                )
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            decodeLegacyPhoto(bytes.array(), bytes.remaining())
        }
        if (bitmap.width <= MAX_SIDE && bitmap.height <= MAX_SIDE) return bitmap
        val scale = MAX_SIDE.toDouble() / max(bitmap.width, bitmap.height)
        return bitmap.scale(
            (bitmap.width * scale).roundToInt().coerceAtLeast(1),
            (bitmap.height * scale).roundToInt().coerceAtLeast(1),
            true,
        ).also { if (it !== bitmap) bitmap.recycle() }
    }

    private fun decodeLegacyPhoto(bytes: ByteArray, length: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, length, bounds)
        checkDimensions(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample >= MAX_SIDE * 2) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, length, options)
            ?: throw IOException("The selected file is not a supported photo.")
        val orientation = try {
            ExifInterface(ByteArrayInputStream(bytes, 0, length)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL,
            )
        } catch (_: IOException) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val matrix = Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(270f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
            }
        }
        return if (matrix.isIdentity) bitmap else {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                .also { if (it !== bitmap) bitmap.recycle() }
        }
    }

    private fun checkDimensions(width: Int, height: Int) {
        if (width <= 0 || height <= 0 || width.toLong() * height > MAX_PIXELS) {
            throw IOException("The selected photo has unsupported dimensions.")
        }
    }

    companion object {
        const val MAX_SIDE = 1_280
        private const val MAX_INPUT_BYTES = 16 * 1_024 * 1_024
        private const val MAX_PIXELS = 64_000_000L
        private val PHOTO_PATH = Regex("artifacts/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg")
    }
}
