package com.example.sidequest

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.filters.SdkSuppress
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.provider.MediaStore
import android.util.Log
import com.example.sidequest.data.quest.QuestRepository
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Explicit UI-test setup using an existing completed quest, without depending on map availability. */
@RunWith(AndroidJUnit4::class)
class QuestDiscoveryUiFixtureTest {
    @Test
    fun replayCompletedQuestForDiscoveryUiChecks(): Unit = runBlocking {
        assumeTrue(
            "Enable explicitly to replay the latest completed quest in the development app database.",
            InstrumentationRegistry.getArguments().getString("discoveryUiFixture") == "true",
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = QuestRepository(context)
        val saved = checkNotNull(repository.journal.first().firstOrNull { it.isComplete }) {
            "A completed development quest is required."
        }
        val replay = saved.adventure.copy(
            id = UUID.randomUUID().toString(),
            title = "QA replay: ${saved.adventure.title}".take(64),
        )
        assertTrue(repository.start(replay))
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    fun preparePhotoPickerFixture() {
        assumeTrue("Enable explicitly to create a synthetic photo for the UI check.",
            InstrumentationRegistry.getArguments().getString("photoUiFixture") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bitmap = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(245, 245, 235))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 90, 210) }
        canvas.drawCircle(320f, 240f, 140f, paint)
        paint.color = Color.rgb(245, 190, 30)
        paint.strokeWidth = 24f
        for (index in 0..2) canvas.drawLine(110f, 440f + index * 50f, 530f, 440f + index * 50f, paint)
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "SideQuest QA shapes.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SideQuest-UI-Fixture/")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        try {
            context.contentResolver.openOutputStream(uri).use { output ->
                checkNotNull(output)
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output))
            }
            context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            Log.i("PhotoUiFixture", "Synthetic shapes image ready for the system photo picker: $uri")
        } finally {
            bitmap.recycle()
        }
    }
}
