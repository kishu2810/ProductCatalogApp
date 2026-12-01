package com.productcatalog.android.data.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import coil3.SingletonImageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import com.productcatalog.android.ui.annotation.Stroke
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/** Renders annotation strokes onto an image and stores the result on the device. */
interface AnnotationExporter {
    /**
     * Draws [strokes] over the image at [sourceUri] and writes the result to
     * app-private storage. Returns the new image's `file://` URI.
     *
     * @throws AnnotationExportException if the image cannot be loaded or written.
     */
    suspend fun export(sourceUri: String, strokes: List<Stroke>): String
}

class AnnotationExportException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Loads the source through Coil (the same loader the screen uses, so EXIF
 * rotation is applied identically and strokes line up), draws the strokes at
 * full resolution and saves a PNG to `filesDir/annotations/`. Nothing is uploaded.
 */
class FileAnnotationExporter(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AnnotationExporter {

    private val appContext = context.applicationContext
    private val outputDir: File get() = File(appContext.filesDir, DIRECTORY)

    override suspend fun export(sourceUri: String, strokes: List<Stroke>): String {
        val source = loadBitmap(sourceUri)
        return withContext(ioDispatcher) {
            val annotated = source.copy(Bitmap.Config.ARGB_8888, true)
                ?: throw AnnotationExportException("Not enough memory to edit this image.")
            try {
                drawStrokes(annotated, strokes)
                Uri.fromFile(writePng(annotated)).toString()
            } finally {
                annotated.recycle()
            }
        }
    }

    private suspend fun loadBitmap(uri: String): Bitmap {
        val request = ImageRequest.Builder(appContext)
            .data(uri)
            .size(MAX_DIMENSION_PX)
            .precision(Precision.INEXACT) // downscale large photos, never upscale small ones
            .allowHardware(false) // software bitmap so it can be copied and drawn on
            .build()
        return when (val result = SingletonImageLoader.get(appContext).execute(request)) {
            is SuccessResult -> result.image.toBitmap()
            is ErrorResult -> throw AnnotationExportException("Couldn't load the image.", result.throwable)
        }
    }

    private fun drawStrokes(bitmap: Bitmap, strokes: List<Stroke>) {
        val canvas = Canvas(bitmap)
        val width = bitmap.width.toFloat()
        val height = bitmap.height.toFloat()
        strokes.forEach { stroke ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = stroke.color.toInt()
                strokeWidth = stroke.widthPx(width)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val points = stroke.toPixels(width, height)
            if (points.size == 1) {
                // A tap leaves a dot.
                paint.style = Paint.Style.FILL
                canvas.drawCircle(points[0].first, points[0].second, paint.strokeWidth / 2f, paint)
            } else if (points.size > 1) {
                paint.style = Paint.Style.STROKE
                val path = Path().apply {
                    moveTo(points[0].first, points[0].second)
                    points.drop(1).forEach { (x, y) -> lineTo(x, y) }
                }
                canvas.drawPath(path, paint)
            }
        }
    }

    /** Writes to a temp file first so a failure never leaves a half-written image behind. */
    private fun writePng(bitmap: Bitmap): File {
        val dir = outputDir
        if (!dir.isDirectory && !dir.mkdirs()) throw AnnotationExportException("Couldn't create the image folder.")
        val target = File(dir, "annotated_${UUID.randomUUID()}.png")
        val temp = File(dir, "${target.name}.tmp")
        try {
            val written = temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (!written || !temp.renameTo(target)) throw IOException("Could not write ${target.name}")
            return target
        } catch (e: IOException) {
            temp.delete()
            throw AnnotationExportException("Couldn't save the annotated image.", e)
        }
    }

    companion object {
        const val DIRECTORY = "annotations"
        /** Caps memory use: a 2048 px ARGB bitmap is at most 16 MB. */
        const val MAX_DIMENSION_PX = 2048
    }
}
