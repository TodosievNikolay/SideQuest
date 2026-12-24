package com.example.sidequest.feature.quest

import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.sidequest.R
import com.example.sidequest.data.photo.ArtifactPhotoStore
import com.example.sidequest.data.report.AiReportSource
import com.example.sidequest.domain.adventure.AiInferenceSource
import com.example.sidequest.domain.adventure.QuestArtifact
import com.example.sidequest.feature.report.AiReportControl
import java.io.IOException
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ArtifactPhotoPanel(
    questId: String,
    chapterIndex: Int,
    artifact: QuestArtifact?,
    photoState: PhotoUiState,
    saving: Boolean,
    onPhotoSelected: (String, Int, Uri) -> Unit,
    onAnalyzePhoto: (String, Int, String) -> Unit,
    onRemovePhoto: (String, Int, String) -> Unit,
    onUseDescription: (String) -> Unit,
) {
    var pickerQuestId by rememberSaveable { mutableStateOf<String?>(null) }
    var pickerChapterIndex by rememberSaveable { mutableStateOf(-1) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val selectedQuestId = pickerQuestId
        val selectedChapterIndex = pickerChapterIndex
        pickerQuestId = null
        pickerChapterIndex = -1
        if (uri != null && selectedQuestId != null && selectedChapterIndex >= 0) {
            onPhotoSelected(selectedQuestId, selectedChapterIndex, uri)
        }
    }
    val context = LocalContext.current
    val store = remember(context) { ArtifactPhotoStore(context) }
    val hasCamera = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    // Kept with the quest and chapter: Android may recreate the app while the camera is open.
    var captureUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var cameraMissing by remember { mutableStateOf(false) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = captureUri
        val selectedQuestId = pickerQuestId
        val selectedChapterIndex = pickerChapterIndex
        captureUri = null
        pickerQuestId = null
        pickerChapterIndex = -1
        if (taken && uri != null && selectedQuestId != null && selectedChapterIndex >= 0) {
            onPhotoSelected(selectedQuestId, selectedChapterIndex, uri)
        }
    }
    val busy = photoState.operation != PhotoOperation.IDLE

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.artifact_photo),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            artifact?.let { ArtifactPhotoPreview(it) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasCamera) OutlinedButton(
                    onClick = {
                        cameraMissing = try {
                            val uri = store.newCapture()
                            pickerQuestId = questId
                            pickerChapterIndex = chapterIndex
                            captureUri = uri
                            camera.launch(uri)
                            false
                        } catch (_: ActivityNotFoundException) {
                            true
                        } catch (_: SecurityException) {
                            true
                        } catch (_: IOException) {
                            true
                        }
                    },
                    enabled = !saving && !busy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Text(
                        stringResource(if (artifact == null) R.string.take_photo else R.string.retake_photo),
                        textAlign = TextAlign.Center,
                    )
                }
                OutlinedButton(
                    onClick = {
                        pickerQuestId = questId
                        pickerChapterIndex = chapterIndex
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !saving && !busy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Text(
                        stringResource(if (artifact == null) R.string.choose_photo else R.string.change_photo),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (cameraMissing) {
                Text(
                    text = stringResource(R.string.camera_unavailable),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            when (photoState.operation) {
                PhotoOperation.IMPORTING -> PhotoProgress(R.string.photo_importing)
                PhotoOperation.ANALYZING -> PhotoProgress(R.string.photo_analyzing)
                PhotoOperation.IDLE -> Unit
            }
            photoState.error?.let { error ->
                Text(
                    text = stringResource(when (error) {
                        PhotoError.IMPORT_FAILED -> R.string.photo_import_error
                        PhotoError.ANALYSIS_FAILED -> R.string.photo_analysis_error
                    }),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (artifact != null) {
                Text(
                    text = stringResource(R.string.photo_analysis_notice),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(
                    onClick = { onAnalyzePhoto(questId, chapterIndex, artifact.id) },
                    enabled = !saving && !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(if (artifact.analysis == null) R.string.analyze_photo else R.string.analyze_photo_again))
                }
                artifact.analysis?.let { description ->
                    PhotoInterpretation(artifact)
                    OutlinedButton(
                        onClick = { onUseDescription(description) },
                        enabled = !saving && !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.use_photo_description))
                    }
                    Text(
                        text = stringResource(R.string.photo_edit_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                TextButton(
                    onClick = { onRemovePhoto(questId, chapterIndex, artifact.id) },
                    enabled = !saving && !photoState.savingPhoto,
                ) {
                    Text(stringResource(R.string.remove_photo))
                }
            }
        }
    }
}

@Composable
internal fun SavedArtifactPhoto(artifact: QuestArtifact) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.photo_from_chapter, artifact.chapterIndex + 1),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
            )
            ArtifactPhotoPreview(artifact)
            if (artifact.analysis != null) PhotoInterpretation(artifact)
        }
    }
}

@Composable
private fun PhotoInterpretation(artifact: QuestArtifact) {
    artifact.inferenceSource?.let { source ->
        Text(
            text = stringResource(when (source) {
                AiInferenceSource.CLOUD -> R.string.photo_source_cloud
                AiInferenceSource.ON_DEVICE -> R.string.photo_source_on_device
            }),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.secondary,
        )
    }
    artifact.modelVersion?.takeIf { it.isNotBlank() }?.let { version ->
        Text(
            text = stringResource(R.string.photo_model_version, version),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    val description = artifact.analysis.orEmpty()
    Text(text = description, style = MaterialTheme.typography.bodyMedium)
    if (description.isNotBlank()) AiReportControl(AiReportSource.PHOTO, description)
}

private data class PhotoPreviewState(val bitmap: Bitmap? = null, val loading: Boolean = true)

@Composable
internal fun ArtifactPhotoPreview(artifact: QuestArtifact, maxHeight: Dp = 260.dp) {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { ArtifactPhotoStore(context) }
    val preview by produceState(PhotoPreviewState(), artifact.id, artifact.relativePath) {
        value = PhotoPreviewState()
        value = PhotoPreviewState(
            bitmap = try {
                store.loadBitmap(artifact.relativePath)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            },
            loading = false,
        )
    }
    when {
        preview.loading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        preview.bitmap != null -> preview.bitmap?.let { bitmap ->
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.artifact_photo_description),
                modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight),
                contentScale = ContentScale.Fit,
            )
        }
        else -> Text(
            text = stringResource(R.string.photo_preview_unavailable),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun PhotoProgress(message: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        Text(
            text = stringResource(message),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
