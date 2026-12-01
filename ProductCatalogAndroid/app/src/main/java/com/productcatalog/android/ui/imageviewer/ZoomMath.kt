package com.productcatalog.android.ui.imageviewer

/**
 * Zoom/pan state of an image drawn centered in its container with
 * `graphicsLayer` (transform origin at the center). A content point q (relative
 * to the center) appears on screen at `offset + scale * q`.
 */
data class ZoomTransform(
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
) {
    val isIdentity: Boolean get() = scale == 1f && offsetX == 0f && offsetY == 0f
}

/** Size helper kept free of Compose types so the math can be unit-tested on the JVM. */
data class Dimensions(val width: Float, val height: Float) {
    val isEmpty: Boolean get() = width <= 0f || height <= 0f

    /** Size of [content] scaled to fit inside this box (ContentScale.Fit). */
    fun fit(content: Dimensions): Dimensions {
        if (isEmpty || content.isEmpty) return this
        val factor = minOf(width / content.width, height / content.height)
        return Dimensions(content.width * factor, content.height * factor)
    }
}

object ZoomMath {
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 5f
    const val DOUBLE_TAP_SCALE = 2.5f

    /**
     * Applies one pinch/pan gesture step: zooms by [zoom] around [centroidX]/[centroidY]
     * (container coordinates), adds the pan, then clamps scale and offset.
     */
    fun applyGesture(
        current: ZoomTransform,
        centroidX: Float,
        centroidY: Float,
        panX: Float,
        panY: Float,
        zoom: Float,
        container: Dimensions,
        content: Dimensions,
    ): ZoomTransform {
        val newScale = (current.scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
        val factor = newScale / current.scale
        // Keep the content point under the fingers fixed while scaling.
        val cx = centroidX - container.width / 2f
        val cy = centroidY - container.height / 2f
        val moved = ZoomTransform(
            scale = newScale,
            offsetX = cx - (cx - current.offsetX) * factor + panX,
            offsetY = cy - (cy - current.offsetY) * factor + panY,
        )
        return clamp(moved, container, content)
    }

    /**
     * Limits panning so the image edge never moves inside the container edge;
     * an axis where the zoomed image is smaller than the container stays centered.
     */
    fun clamp(transform: ZoomTransform, container: Dimensions, content: Dimensions): ZoomTransform {
        val scale = transform.scale.coerceIn(MIN_SCALE, MAX_SCALE)
        val maxX = ((content.width * scale - container.width) / 2f).coerceAtLeast(0f)
        val maxY = ((content.height * scale - container.height) / 2f).coerceAtLeast(0f)
        return ZoomTransform(
            scale = scale,
            offsetX = transform.offsetX.coerceIn(-maxX, maxX),
            offsetY = transform.offsetY.coerceIn(-maxY, maxY),
        )
    }

    /** Double tap: zoom in on the tapped point, or reset when already zoomed. */
    fun doubleTap(
        current: ZoomTransform,
        tapX: Float,
        tapY: Float,
        container: Dimensions,
        content: Dimensions,
    ): ZoomTransform =
        if (current.scale > MIN_SCALE) {
            reset()
        } else {
            applyGesture(current, tapX, tapY, 0f, 0f, DOUBLE_TAP_SCALE / current.scale, container, content)
        }

    fun reset() = ZoomTransform()
}
