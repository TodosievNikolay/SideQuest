package com.example.sidequest.feature.generator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.sidequest.R
import kotlinx.coroutines.delay

/** Says what the app is busy with, admits when it takes long, and always offers a way out. */
@Composable
internal fun GenerationProgress(stage: GenerationStage, cancelLabel: String, onCancel: () -> Unit) {
    var slow by remember(stage) { mutableStateOf(false) }
    LaunchedEffect(stage) {
        delay(SLOW_AFTER_MILLIS)
        slow = true
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            Text(
                text = stringResource(
                    when {
                        slow -> R.string.generation_slow
                        stage == GenerationStage.PLACES -> R.string.generation_places
                        else -> R.string.generation_story
                    },
                ),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(cancelLabel)
        }
    }
}

/** Most stories are ready in 2 to 8 seconds, but one can take half a minute. */
private const val SLOW_AFTER_MILLIS = 10_000L
