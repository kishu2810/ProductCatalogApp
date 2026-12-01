package com.productcatalog.android.ui.annotation

/**
 * A point in image-relative coordinates: (0,0) is the image's top-left corner
 * and (1,1) its bottom-right, whatever size the image is drawn at. This keeps
 * strokes aligned with the image across screen sizes, rotation and export.
 */
data class NormalizedPoint(val x: Float, val y: Float) {
    companion object {
        /** Converts a touch position inside a [width] x [height] image area, clamped to the image. */
        fun fromPosition(x: Float, y: Float, width: Float, height: Float): NormalizedPoint? {
            if (width <= 0f || height <= 0f) return null
            return NormalizedPoint((x / width).coerceIn(0f, 1f), (y / height).coerceIn(0f, 1f))
        }
    }
}

/**
 * One freehand stroke. [widthFraction] is the line width as a fraction of the
 * image width, so the line looks the same on screen and in the exported file.
 */
data class Stroke(
    val points: List<NormalizedPoint>,
    val color: Long = AnnotationDefaults.STROKE_COLOR,
    val widthFraction: Float = AnnotationDefaults.STROKE_WIDTH_FRACTION,
) {
    /** Stroke width in pixels for an image (or on-screen area) [imageWidth] pixels wide. */
    fun widthPx(imageWidth: Float): Float = (widthFraction * imageWidth).coerceAtLeast(1f)

    /** Points mapped onto a [width] x [height] pixel surface. */
    fun toPixels(width: Float, height: Float): List<Pair<Float, Float>> =
        points.map { it.x * width to it.y * height }
}

object AnnotationDefaults {
    /** Opaque red (ARGB): visible on most product photos. */
    const val STROKE_COLOR: Long = 0xFFE53935
    /** About 1% of the image width. */
    const val STROKE_WIDTH_FRACTION: Float = 0.01f
}
