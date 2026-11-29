package com.example.sidequest

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sidequest.data.ai.FirebaseArtifactAnalyzer
import com.example.sidequest.domain.adventure.AiInferenceSource
import com.example.sidequest.domain.adventure.OnDeviceAvailability
import com.example.sidequest.domain.adventure.QuestArtifact
import com.google.firebase.Firebase
import com.google.firebase.ai.InferenceMode
import com.google.firebase.ai.OnDeviceConfig
import com.google.firebase.ai.OnDeviceModelOption
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.PublicPreviewAPI
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FirebaseArtifactAnalysisTest {
    @OptIn(PublicPreviewAPI::class)
    @Test
    fun reportsPhysicalModelCategories(): Unit = runBlocking {
        assumeTrue("Enable explicitly on a connected physical device.",
            InstrumentationRegistry.getArguments().getString("physicalModelCheck") == "true")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        instrumentation.waitForIdleSync()
        try {
            for (option in listOf(OnDeviceModelOption.STABLE, OnDeviceModelOption.PREVIEW_FAST)) {
                val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                    "gemini-3.5-flash-lite",
                    onDeviceConfig = OnDeviceConfig(mode = InferenceMode.ONLY_ON_DEVICE, modelOption = option),
                )
                val extension = model.onDeviceExtension
                val status = withTimeoutOrNull(8_000L) { extension?.checkStatus() }
                val name = try {
                    withTimeoutOrNull(3_000L) { extension?.getModelName() }
                } catch (_: Exception) { null }
                Log.i("Nano4DeviceCheck", "category=$option status=$status model=${name.orEmpty()}")
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    @Test
    fun interpretsAnActualBitmapAndReportsTheInferenceSource(): Unit = runBlocking {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue("Enable explicitly to send a photo-analysis request.", arguments.getString("photoSmokeTest") == "true")
        val expected = arguments.getString("expectedInferenceSource") ?: "CLOUD"
        check(expected in setOf("CLOUD", "ON_DEVICE")) { "Choose CLOUD or ON_DEVICE for this explicit test." }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val foregroundActivity = if (expected == "ON_DEVICE") {
            instrumentation.startActivitySync(
                Intent(instrumentation.targetContext, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            ).also { instrumentation.waitForIdleSync() }
        } else null
        val bitmap = testImage()
        try {
            val analyzer = FirebaseArtifactAnalyzer()
            val interpretation = if (expected == "ON_DEVICE") analyzer.analyzeOnDevice(bitmap) else analyzer.analyze(bitmap)

            assertEquals(AiInferenceSource.valueOf(expected), interpretation.inferenceSource)
            assertTrue(interpretation.description.length in 1..QuestArtifact.MAX_ANALYSIS_LENGTH)
            assertFalse(interpretation.description.contains("```"))
            assertTrue("The model must describe a visible feature of the test image.",
                listOf("blue", "circle", "round", "yellow", "line", "stripe").any {
                    interpretation.description.contains(it, ignoreCase = true)
                })
            if (expected == "ON_DEVICE") {
                val modelVersion = interpretation.modelVersion.orEmpty()
                assertTrue("The reported model must identify Nano 4 before claiming a verified Nano 4 run: $modelVersion",
                    Regex("nano[- _]?(v)?4", RegexOption.IGNORE_CASE).containsMatchIn(modelVersion))
            }
            Log.i("ArtifactAnalysisCheck", "Verified ${interpretation.inferenceSource}; model=${interpretation.modelVersion.orEmpty()}")
        } finally {
            bitmap.recycle()
            foregroundActivity?.let { activity -> instrumentation.runOnMainSync { activity.finish() } }
        }
    }

    @Test
    fun emulatorAvailabilityDoesNotPretendNanoIsAvailable(): Unit = runBlocking {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue("Enable explicitly to query AICore availability.", arguments.getString("onDeviceAvailabilityTest") == "true")
        assumeTrue("This assertion targets an emulator, not a physical-device availability check.",
            Build.FINGERPRINT.contains("generic", ignoreCase = true) ||
                Build.MODEL.contains("sdk", ignoreCase = true) || Build.HARDWARE.contains("ranchu", ignoreCase = true))

        val availability = FirebaseArtifactAnalyzer().availability()

        assertTrue("The emulator must not claim that a real on-device model is ready.",
            availability == OnDeviceAvailability.UNAVAILABLE || availability == OnDeviceAvailability.UNKNOWN)
        Log.i("ArtifactAnalysisCheck", "Emulator Nano 4 availability: $availability; no model download was requested.")
    }

    private fun testImage(): Bitmap = Bitmap.createBitmap(384, 384, Bitmap.Config.ARGB_8888).also { bitmap ->
        // This generated image is only test input; the interpretation comes from the real configured provider.
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(245, 245, 235))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.rgb(30, 90, 210)
        canvas.drawCircle(192f, 145f, 82f, paint)
        paint.color = Color.rgb(245, 190, 30)
        paint.strokeWidth = 15f
        for (index in 0..2) canvas.drawLine(70f, 270f + index * 28f, 315f, 270f + index * 28f, paint)
    }
}
