package com.yourname.stickermaker

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.Build
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

class StickerProcessor(private val context: Context) {

    private val segmenter = SubjectSegmentation.getClient(
        SubjectSegmenterOptions.Builder()
            .enableForegroundBitmap()
            .build()
    )

    suspend fun loadBitmapFromUri(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        }
    }

    suspend fun removeBackground(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val image = InputImage.fromBitmap(source, 0)
        val result = segmenter.process(image).await()
        result.foregroundBitmap ?: source
    }

    fun renderStickerBitmap(source: Bitmap, caption: String): Bitmap {
        val canvasBitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBitmap)

        val scale = minOf(480f / source.width, 480f / source.height)
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        val resized = Bitmap.createScaledBitmap(source, w, h, true)

        canvas.drawBitmap(resized, (512 - w) / 2f, (512 - h) / 2f, null)

        if (caption.isNotBlank()) {
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 54f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
                style = Paint.Style.STROKE
                strokeWidth = 10f
            }
            val fill = Paint(stroke).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            canvas.drawText(caption.take(24), 256f, 472f, stroke)
            canvas.drawText(caption.take(24), 256f, 472f, fill)
        }
        return canvasBitmap
    }

    fun saveWebPSticker(bitmap512: Bitmap, outputFile: File) {
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }

        var quality = 90
        val out = ByteArrayOutputStream()
        do {
            out.reset()
            bitmap512.compress(format, quality, out)
            quality -= 10
        } while (out.size() > 98_000 && quality > 10)

        FileOutputStream(outputFile).use { it.write(out.toByteArray()) }
    }

    fun saveTrayIcon(bitmap512: Bitmap, outputFile: File) {
        val tray = Bitmap.createScaledBitmap(bitmap512, 96, 96, true)
        FileOutputStream(outputFile).use { tray.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }
}
