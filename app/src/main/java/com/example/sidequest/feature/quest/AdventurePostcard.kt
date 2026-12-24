package com.example.sidequest.feature.quest

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import com.example.sidequest.R
import com.example.sidequest.core.ui.SideQuestDarkColors
import com.example.sidequest.domain.adventure.QuestDiscovery
import com.example.sidequest.domain.adventure.QuestProgress
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The ending, or the player's own notes while there is none. */
internal fun postcardText(quest: QuestProgress): String =
    quest.epilogue
        ?: quest.discoveries.sortedBy(QuestDiscovery::chapterIndex).map { it.text.trim() }.filter(String::isNotEmpty)
            .joinToString("\n") { "“$it”" }.ifEmpty { quest.adventure.introduction }

/**
 * A picture of an adventure for messengers and social networks. It is drawn directly, so it looks the same on
 * every phone, whatever the screen size, text size or theme.
 */
internal object AdventurePostcard {
    const val WIDTH = 1_080
    const val MAX_HEIGHT = 1_350
    private const val MIN_HEIGHT = 1_080
    private const val MARGIN = 72
    private const val TEXT_WIDTH = WIDTH - 2 * MARGIN
    private const val ABOVE_TITLE = 44
    private const val ABOVE_CITY = 12
    private const val ABOVE_TEXT = 32
    private const val FOOTER_HEIGHT = 140
    private const val DRAWING_HEIGHT = WIDTH * 126 / 360
    private const val MIN_PHOTO_HEIGHT = 420
    private const val MAX_PHOTO_HEIGHT = 720
    private const val MAX_TEXT_SIZE = 50
    private const val MIN_TEXT_SIZE = 24

    private val heavy: Typeface get() = Typeface.create("sans-serif-black", Typeface.NORMAL)

    private fun title(quest: QuestProgress) =
        layout(quest.adventure.title, 64f, SideQuestDarkColors.primary.toArgb(), heavy, maxLines = 3)

    private fun city(quest: QuestProgress) =
        quest.adventure.cityName?.let { layout(it, 34f, SideQuestDarkColors.secondary.toArgb(), maxLines = 1) }

    /** What the title and the smallest picture leave for the text. */
    internal fun textSpace(quest: QuestProgress, hasPhoto: Boolean): Int {
        val header = ABOVE_TITLE + title(quest).height + (city(quest)?.let { ABOVE_CITY + it.height } ?: 0) + ABOVE_TEXT
        return MAX_HEIGHT - (if (hasPhoto) MIN_PHOTO_HEIGHT else DRAWING_HEIGHT) - header - FOOTER_HEIGHT
    }

    /** Shows [photo] at the top, or the app's own drawing without one. */
    fun draw(context: Context, quest: QuestProgress, photo: Bitmap?): Bitmap {
        val space = textSpace(quest, photo != null)
        val body = body(postcardText(quest), space)
        // A photo gets the room that a short text leaves; what is still empty after that is cut off.
        val unused = space - body.height
        val photoGrowth = if (photo == null) 0 else unused.coerceAtMost(MAX_PHOTO_HEIGHT - MIN_PHOTO_HEIGHT)
        val pictureHeight = if (photo == null) DRAWING_HEIGHT else MIN_PHOTO_HEIGHT + photoGrowth
        val bitmap = createBitmap(WIDTH, (MAX_HEIGHT - unused + photoGrowth).coerceIn(MIN_HEIGHT, MAX_HEIGHT))
        val canvas = Canvas(bitmap)
        canvas.drawColor(SideQuestDarkColors.background.toArgb())
        if (photo == null) {
            ContextCompat.getDrawable(context, R.drawable.river_walk)?.apply { setBounds(0, 0, WIDTH, pictureHeight) }?.draw(canvas)
        } else {
            val shown = centerCrop(photo.width, photo.height, WIDTH, pictureHeight)
            canvas.drawBitmap(photo, shown, Rect(0, 0, WIDTH, pictureHeight), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        var y = pictureHeight
        fun place(layout: StaticLayout, gap: Int) {
            y += gap
            canvas.withTranslation(MARGIN.toFloat(), y.toFloat()) { layout.draw(this) }
            y += layout.height
        }
        place(title(quest), ABOVE_TITLE)
        city(quest)?.let { place(it, ABOVE_CITY) }
        place(body, ABOVE_TEXT)
        drawFooter(context, canvas)
        return bitmap
    }

    /** The text in the largest size that shows all of it in [space]; the player's own long notes may end in an ellipsis. */
    internal fun body(text: String, space: Int): StaticLayout {
        val color = SideQuestDarkColors.onBackground.toArgb()
        val sizes = (MAX_TEXT_SIZE downTo MIN_TEXT_SIZE step 2).asSequence().map { layout(text, it.toFloat(), color) }
        sizes.firstOrNull { it.height <= space }?.let { return it }
        val smallest = layout(text, MIN_TEXT_SIZE.toFloat(), color)
        val lines = (0 until smallest.lineCount).count { smallest.getLineBottom(it) <= space }
        return layout(text, MIN_TEXT_SIZE.toFloat(), color, maxLines = lines.coerceAtLeast(1))
    }

    private fun drawFooter(context: Context, canvas: Canvas) {
        val colors = SideQuestDarkColors
        val center = canvas.height - FOOTER_HEIGHT / 2f
        ContextCompat.getDrawable(context, R.drawable.ic_trail)?.apply {
            setBounds(MARGIN, center.toInt() - 30, MARGIN + 60, center.toInt() + 30)
        }?.draw(canvas)
        val name = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 42f
            typeface = heavy
            color = colors.primary.toArgb()
        }
        val app = context.getString(R.string.app_name)
        canvas.drawText(app, MARGIN + 76f, center + 15, name)
        val motto = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 30f
            textAlign = Paint.Align.RIGHT
            color = colors.onSurfaceVariant.toArgb()
        }
        canvas.drawText(context.getString(R.string.onboarding_title), (WIDTH - MARGIN).toFloat(), center + 11, motto)
    }

    private fun layout(text: String, size: Float, color: Int, typeface: Typeface = Typeface.DEFAULT, maxLines: Int = Int.MAX_VALUE): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            this.typeface = typeface
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, TEXT_WIDTH)
            .setLineSpacing(0f, 1.12f)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setMaxLines(maxLines)
            .build()
    }

    /** The largest centred part of a [width]×[height] picture with the proportions of the target. */
    internal fun centerCrop(width: Int, height: Int, targetWidth: Int, targetHeight: Int): Rect {
        val cropWidth = minOf(width.toLong(), height.toLong() * targetWidth / targetHeight).toInt().coerceAtLeast(1)
        val cropHeight = minOf(height.toLong(), width.toLong() * targetHeight / targetWidth).toInt().coerceAtLeast(1)
        val left = (width - cropWidth) / 2
        val top = (height - cropHeight) / 2
        return Rect(left, top, left + cropWidth, top + cropHeight)
    }

    private fun folder(context: Context) = File(context.cacheDir, "shared")

    /** Forgets the last shared picture; it may show an adventure or a photo that the player has just deleted. */
    suspend fun discard(context: Context) {
        withContext(Dispatchers.IO) { folder(context).deleteRecursively() }
    }

    /** Lets the app picked by the player read [picture] at the returned address. */
    suspend fun save(context: Context, picture: Bitmap): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.photos", write(context, picture))

    /** Stores the picture in place of the previous one. */
    internal suspend fun write(context: Context, picture: Bitmap): File = withContext(Dispatchers.IO) {
        val folder = folder(context)
        folder.deleteRecursively()
        if (!folder.mkdirs()) throw IOException("Could not prepare a file for sharing.")
        File(folder, "${UUID.randomUUID()}.jpg").also { file ->
            file.outputStream().use {
                if (!picture.compress(Bitmap.CompressFormat.JPEG, 92, it)) throw IOException("Could not write the picture.")
            }
        }
    }
}
