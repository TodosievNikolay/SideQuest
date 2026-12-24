package com.example.sidequest.feature.quest

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.sidequest.R
import com.example.sidequest.data.photo.ArtifactPhotoStore
import com.example.sidequest.domain.adventure.QuestArtifact
import com.example.sidequest.domain.adventure.QuestProgress
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shows the exact picture before it leaves the phone, so the player decides whether their photo is on it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShareAdventureDialog(quest: QuestProgress, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photos = remember(quest) {
        quest.artifacts.filter { it.chapterIndex < quest.completedChapters }.sortedBy(QuestArtifact::chapterIndex)
    }
    // The chapter whose photo is on the picture; none stands for the app's drawing.
    var photoChapter by rememberSaveable { mutableStateOf(photos.lastOrNull()?.chapterIndex) }
    var problem by rememberSaveable { mutableStateOf<Int?>(null) }
    var sending by remember { mutableStateOf(false) }
    val picture by produceState<Bitmap?>(null, quest, photoChapter) {
        value = null
        problem = null
        value = try {
            drawPostcard(context, quest, photos.firstOrNull { it.chapterIndex == photoChapter })
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            problem = R.string.share_picture_failed
            null
        }
    }
    val heading = stringResource(R.string.share_adventure_heading)
    val footer = stringResource(R.string.share_adventure_footer)
    val chooserTitle = stringResource(R.string.share_adventure)

    fun send(intent: Intent) {
        val chooser = Intent.createChooser(intent.setAction(Intent.ACTION_SEND).putExtra(Intent.EXTRA_SUBJECT, quest.adventure.title), chooserTitle)
        if (openFirstAvailable({ context.startActivity(chooser) })) onDismiss() else problem = R.string.share_unavailable
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_adventure)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val shown = picture
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .aspectRatio(AdventurePostcard.WIDTH.toFloat() / (shown?.height ?: AdventurePostcard.MAX_HEIGHT)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (shown != null) {
                        Image(
                            bitmap = shown.asImageBitmap(),
                            contentDescription = stringResource(R.string.share_picture_description, quest.adventure.title),
                            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium),
                        )
                    } else if (problem == null) {
                        CircularProgressIndicator()
                    }
                }
                if (photos.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = photoChapter == null,
                            onClick = { photoChapter = null },
                            label = { Text(stringResource(R.string.share_picture_drawing)) },
                        )
                        photos.forEach { photo ->
                            FilterChip(
                                selected = photoChapter == photo.chapterIndex,
                                onClick = { photoChapter = photo.chapterIndex },
                                label = { Text(stringResource(R.string.photo_from_chapter, photo.chapterIndex + 1)) },
                            )
                        }
                    }
                }
                problem?.let {
                    Text(
                        text = stringResource(it),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val ready = picture ?: return@TextButton
                    sending = true
                    scope.launch {
                        try {
                            val uri = AdventurePostcard.save(context, ready)
                            send(pictureToSend(uri, "$heading ${quest.adventure.title}\n$footer"))
                        } catch (_: IOException) {
                            problem = R.string.share_picture_failed
                        }
                        sending = false
                    }
                },
                enabled = picture != null && !sending,
            ) { Text(stringResource(R.string.share_picture)) }
        },
        dismissButton = {
            TextButton(
                onClick = { send(Intent().setType("text/plain").putExtra(Intent.EXTRA_TEXT, adventureShareText(quest, heading, footer))) },
                enabled = !sending,
            ) { Text(stringResource(R.string.share_text)) }
        },
    )
}

internal fun pictureToSend(uri: Uri, message: String): Intent = Intent()
    .setType("image/jpeg")
    .putExtra(Intent.EXTRA_STREAM, uri)
    .putExtra(Intent.EXTRA_TEXT, message)
    // Lets the share sheet and the chosen app read this one file.
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    .apply { clipData = ClipData.newRawUri(null, uri) }

private suspend fun drawPostcard(context: Context, quest: QuestProgress, photo: QuestArtifact?): Bitmap {
    val bitmap = photo?.let { ArtifactPhotoStore(context).loadBitmap(it.relativePath) }
    return withContext(Dispatchers.Default) { AdventurePostcard.draw(context, quest, bitmap) }
}
