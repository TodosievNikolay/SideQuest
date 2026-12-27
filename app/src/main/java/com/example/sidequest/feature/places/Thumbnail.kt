package com.example.sidequest.feature.places

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.example.sidequest.data.photo.ArtifactPhotoStore
import com.example.sidequest.data.photo.PlacePhotoStore
import com.example.sidequest.data.places.orNothing
import com.example.sidequest.domain.adventure.PlacePhoto
import com.example.sidequest.domain.adventure.QuestArtifact
import com.example.sidequest.domain.adventure.QuestProgress
import com.example.sidequest.domain.adventure.VisitedPlace
import com.example.sidequest.domain.adventure.photo

/** A photo of the place itself, or one the player took. */
internal sealed interface Picture {
    val key: String
    suspend fun load(context: Context): Bitmap?

    data class OfPlace(val photo: PlacePhoto) : Picture {
        override val key get() = photo.url
        override suspend fun load(context: Context) = PlacePhotoStore(context).load(photo, small = true)
    }

    data class Own(val artifact: QuestArtifact) : Picture {
        override val key get() = artifact.relativePath
        override suspend fun load(context: Context) =
            orNothing { ArtifactPhotoStore(context).loadBitmap(artifact.relativePath, small = true) }
    }
}

/** The player's photo may be a crack in a wall, so the place is easier to recognise in the other one. */
internal val VisitedPlace.pictures: List<Picture>
    get() = listOfNotNull(place.photo?.let(Picture::OfPlace)) + visits.flatMap { it.photos }.map(Picture::Own)

/** An adventure is remembered by what the player saw, and by its places only when there is no such photo. */
internal val QuestProgress.pictures: List<Picture>
    get() = artifacts.sortedByDescending { it.chapterIndex }.map(Picture::Own) +
        adventure.chapters.mapNotNull { it.place?.photo }.distinct().map(Picture::OfPlace)

/**
 * The first of the [pictures] that can be loaded, or the [icon]. It has no room for the author of a photo, so whatever
 * shows it must lead to the photo with its credit.
 */
@Composable
internal fun Thumbnail(pictures: List<Picture>, @DrawableRes icon: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val colors = MaterialTheme.colorScheme
    Box(modifier.background(colors.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        key(pictures) {
            val bitmap by produceState(pictures.firstNotNullOfOrNull { recent[it.key] }) {
                if (value == null) {
                    value = pictures.firstNotNullOfOrNull { picture ->
                        picture.load(context)?.also { recent.put(picture.key, it) }
                    }
                }
            }
            val loaded = bitmap
            if (loaded != null) {
                Image(
                    bitmap = remember(loaded) { loaded.asImageBitmap() },
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(painterResource(icon), null, Modifier.fillMaxSize(0.42f), tint = colors.secondary)
            }
        }
    }
}

/** Coming back to a list shouldn't make its pictures blink. About two screens of them. */
private val recent = LruCache<String, Bitmap>(24)
