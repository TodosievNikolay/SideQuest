package com.example.sidequest.data.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.sidequest.data.places.downloadHttps
import com.example.sidequest.data.places.orNothing
import com.example.sidequest.domain.adventure.PlacePhoto
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Keeps the photos of the places in the cache, so that they are there on the way without internet. Android may clear
 * them, and then they are downloaded again.
 */
class PlacePhotoStore internal constructor(context: Context, private val download: suspend (url: String) -> ByteArray) {
    constructor(context: Context) : this(
        context,
        { downloadHttps(it, accept = "image/*", MAX_PHOTO_BYTES, readTimeoutMillis = 10_000) },
    )

    private val directory = File(context.applicationContext.cacheDir, "place-photos")

    /** Null when the photo was never downloaded and can't be now. A [small] one is enough for a card. */
    suspend fun load(photo: PlacePhoto, small: Boolean = false): Bitmap? = orNothing {
        withContext(Dispatchers.IO) { BitmapFactory.decodeFile(downloaded(photo).path, if (small) smallPhotoOptions() else null) }
    }

    /** Downloads what isn't here yet. */
    suspend fun prepare(photos: List<PlacePhoto>) = photos.forEach { photo ->
        orNothing { withContext(Dispatchers.IO) { downloaded(photo) } }
    }

    // One at a time: the screen and the preparation may want the same photo at the same moment.
    private suspend fun downloaded(photo: PlacePhoto): File =
        // What is here already doesn't wait for the downloads of others.
        kept(photo) ?: lock.withLock { kept(photo) ?: downloadNow(photo) }

    private fun kept(photo: PlacePhoto): File? = fileOf(photo).takeIf { it.isFile }?.also {
        // The photos of the walk that is going on are the last ones to be removed.
        it.setLastModified(System.currentTimeMillis())
    }

    private suspend fun downloadNow(photo: PlacePhoto): File {
        val file = fileOf(photo)
        val bytes = download(photo.url)
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Could not keep the photo.")
        val unfinished = File(directory, "${file.name}.part")
        unfinished.writeBytes(bytes)
        if (!unfinished.renameTo(file)) throw IOException("Could not keep the photo.")
        directory.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(MAX_PHOTOS).forEach { it.delete() }
        return file
    }

    internal fun fileOf(photo: PlacePhoto): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(photo.url.toByteArray())
        return File(directory, hash.joinToString("") { "%02x".format(it) } + ".jpg")
    }

    internal companion object {
        /** About 40 MB, or the last seventy walks. */
        const val MAX_PHOTOS = 200
        private const val MAX_PHOTO_BYTES = 3 * 1_024 * 1_024
        private val lock = Mutex()
    }
}

/** Half of the width and the height, and so a quarter of the memory. */
internal fun smallPhotoOptions() = BitmapFactory.Options().apply { inSampleSize = 2 }
