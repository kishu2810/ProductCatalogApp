package com.productcatalog.android.ui.imageviewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomMathTest {

    private val container = Dimensions(1000f, 2000f)
    /** A square image fitted into the portrait container: 1000 x 1000. */
    private val content = container.fit(Dimensions(500f, 500f))

    private fun pinch(
        from: ZoomTransform = ZoomTransform(),
        zoom: Float = 1f,
        centroidX: Float = 500f,
        centroidY: Float = 1000f,
        panX: Float = 0f,
        panY: Float = 0f,
    ) = ZoomMath.applyGesture(from, centroidX, centroidY, panX, panY, zoom, container, content)

    @Test
    fun `fit scales content to the container keeping aspect ratio`() {
        assertEquals(Dimensions(1000f, 1000f), content)
        assertEquals(Dimensions(500f, 1000f), Dimensions(1000f, 1000f).fit(Dimensions(100f, 200f)))
    }

    @Test
    fun `pinch zoom is limited to the min and max scale`() {
        assertEquals(ZoomMath.MAX_SCALE, pinch(zoom = 20f).scale, 0f)
        assertEquals(ZoomMath.MIN_SCALE, pinch(zoom = 0.1f).scale, 0f)
    }

    @Test
    fun `zooming keeps the point under the fingers in place`() {
        // Pinch 2x around a point 200px right of center.
        val result = pinch(zoom = 2f, centroidX = 700f)

        // The content point that was under the fingers (q = 200) must still be at screen x = 200.
        assertEquals(2f, result.scale, 0f)
        assertEquals(200f, result.offsetX + result.scale * 200f, 0.001f)
    }

    @Test
    fun `panning is ignored at the original scale`() {
        val result = pinch(panX = 300f, panY = -300f)
        assertTrue(result.isIdentity)
    }

    @Test
    fun `panning when zoomed is clamped so the image edge never leaves the container edge`() {
        val zoomed = pinch(zoom = 2f) // content 2000 x 2000 in a 1000 x 2000 box

        val panned = pinch(from = zoomed, panX = 5000f, panY = 5000f)

        assertEquals(500f, panned.offsetX, 0f) // (2000 - 1000) / 2
        assertEquals(0f, panned.offsetY, 0f) // height exactly fills the container: no vertical pan
    }

    @Test
    fun `zooming back out re-centers the image`() {
        val zoomedAndPanned = pinch(from = pinch(zoom = 3f), panX = 900f)

        val zoomedOut = pinch(from = zoomedAndPanned, zoom = 1f / 3f)

        assertTrue(zoomedOut.isIdentity)
    }

    @Test
    fun `double tap zooms in on the tapped point and a second double tap resets`() {
        val zoomed = ZoomMath.doubleTap(ZoomTransform(), 700f, 1000f, container, content)
        assertEquals(ZoomMath.DOUBLE_TAP_SCALE, zoomed.scale, 0f)
        assertEquals(200f, zoomed.offsetX + zoomed.scale * 200f, 0.001f)

        assertTrue(ZoomMath.doubleTap(zoomed, 0f, 0f, container, content).isIdentity)
    }

    @Test
    fun `reset returns to the original scale and position`() {
        assertTrue(ZoomMath.reset().isIdentity)
    }
}
