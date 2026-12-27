package com.example.sidequest.feature.quest

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sidequest.R
import com.example.sidequest.data.photo.PlacePhotoStore
import com.example.sidequest.domain.adventure.PlacePhoto
import com.example.sidequest.domain.adventure.QuestPlace
import com.example.sidequest.domain.adventure.photo

/** Nothing at all when the place has no photo, or when it can't be loaded without internet. */
@Composable
internal fun PlacePhotoView(place: QuestPlace, modifier: Modifier = Modifier) {
    val photo = place.photo ?: return
    val loaded by rememberPhoto(photo)
    LoadedPhoto(loaded ?: return, photo, place.name, modifier)
}

/** What the walk leads to, before the player decides to go. */
@Composable
internal fun PlacePhotoStrip(stops: List<QuestPlace>) {
    // Two parts of one large park may share a photo.
    val names = remember(stops) {
        stops.groupBy({ it.photo }, { it.name }).mapNotNull { (photo, names) -> photo?.let { it to names.distinct().joinToString() } }
    }
    val photos = names.map { (photo, name) -> Triple(photo, name, rememberPhoto(photo).value) }
    val shown = photos.filter { (_, _, loaded) -> loaded != null }
    if (shown.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // The edge of the next photo tells that there are more of them.
        val width = if (shown.size == 1) maxWidth else maxWidth * 0.86f
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            shown.forEach { (photo, name, loaded) ->
                if (loaded != null) LoadedPhoto(loaded, photo, name, Modifier.width(width), showName = true)
            }
        }
    }
}

private class PhotoLoad(val bitmap: Bitmap?)

/** Null once it is clear that there is no photo to show; a [PhotoLoad] without a bitmap while it is loading. */
@Composable
private fun rememberPhoto(photo: PlacePhoto) = LocalContext.current.applicationContext.let { context ->
    produceState<PhotoLoad?>(PhotoLoad(null), photo.url) {
        value = PhotoLoad(null)
        value = PlacePhotoStore(context).load(photo)?.let(::PhotoLoad)
    }
}

@Composable
private fun LoadedPhoto(
    loaded: PhotoLoad,
    photo: PlacePhoto,
    placeName: String,
    modifier: Modifier = Modifier,
    showName: Boolean = false,
) {
    val uriHandler = LocalUriHandler.current
    val bitmap = loaded.bitmap
    val ratio = bitmap?.let { it.width.toFloat() / it.height }
    var whole by rememberSaveable(photo.url) { mutableStateOf(false) }
    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(if (whole && ratio != null) ratio.coerceAtLeast(TALLEST) else USUAL_RATIO)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .clickable(
                    enabled = bitmap != null,
                    onClickLabel = stringResource(if (whole) R.string.place_photo_smaller else R.string.place_photo_whole),
                ) { whole = !whole },
        ) {
            if (bitmap != null && ratio != null) {
                Image(
                    bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                    contentDescription = stringResource(R.string.place_photo_description, placeName),
                    modifier = Modifier.fillMaxSize(),
                    // A statue would lose its head, so an upright photo is never cut.
                    contentScale = if (whole || ratio < 1f) ContentScale.Fit else ContentScale.Crop,
                )
            }
        }
        if (showName) {
            Text(placeName, Modifier.padding(top = 8.dp), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            text = stringResource(R.string.place_photo_credit, photo.credit),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.place_photo_open), role = Role.Button) {
                    openFirstAvailable({ uriHandler.openUri(photo.page) })
                }
                .padding(top = if (showName) 2.dp else 8.dp, bottom = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private const val USUAL_RATIO = 16f / 9f
private const val TALLEST = 0.6f
