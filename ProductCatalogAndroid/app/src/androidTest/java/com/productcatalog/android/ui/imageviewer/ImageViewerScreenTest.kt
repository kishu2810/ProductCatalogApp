package com.productcatalog.android.ui.imageviewer

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.productcatalog.android.ui.theme.ProductCatalogTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Drives the real viewer on a device/emulator with injected two-finger
 * gestures (adb cannot inject multi-touch without root).
 */
@RunWith(AndroidJUnit4::class)
class ImageViewerScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var image: File

    @Before
    fun setUp() {
        image = File(context.cacheDir, "viewer_test.png")
        val bitmap = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        composeRule.setContent {
            ProductCatalogTheme {
                ImageViewerScreen(imageUri = Uri.fromFile(image).toString(), title = "Test image", onBack = {})
            }
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasZoomLabel(100)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @After
    fun tearDown() {
        image.delete()
    }

    private fun hasZoomLabel(percent: Int) =
        androidx.compose.ui.test.hasContentDescription("Test image, zoom $percent percent")

    private fun zoomPercent(): Int {
        val node = composeRule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Test image, zoom", substring = true))
            .fetchSemanticsNodes().single()
        val label = node.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].single()
        return Regex("zoom (\\d+) percent").find(label)!!.groupValues[1].toInt()
    }

    @Test
    fun pinchOutZoomsInAndResetRestoresOriginalScale() {
        composeRule.onNodeWithText("Reset zoom").assertIsNotEnabled()

        composeRule.onNodeWithContentDescription("Test image", substring = true).performTouchInput {
            pinch(
                start0 = center - Offset(50f, 0f), end0 = center - Offset(300f, 0f),
                start1 = center + Offset(50f, 0f), end1 = center + Offset(300f, 0f),
            )
        }
        composeRule.waitForIdle()

        check(zoomPercent() > 150) { "expected zoom > 150%, was ${zoomPercent()}%" }
        composeRule.onNodeWithText("Reset zoom").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        check(zoomPercent() == 100)
        composeRule.onNodeWithText("Reset zoom").assertIsNotEnabled()
    }

    @Test
    fun zoomIsCappedAtTheMaximumScale() {
        repeat(4) {
            composeRule.onNodeWithContentDescription("Test image", substring = true).performTouchInput {
                pinch(
                    start0 = center - Offset(20f, 0f), end0 = center - Offset(400f, 0f),
                    start1 = center + Offset(20f, 0f), end1 = center + Offset(400f, 0f),
                )
            }
        }
        composeRule.waitForIdle()
        check(zoomPercent() == (ZoomMath.MAX_SCALE * 100).toInt()) { "zoom was ${zoomPercent()}%" }
    }

    @Test
    fun panningWhenZoomedKeepsZoomAndDoesNotCrash() {
        val target = composeRule.onNodeWithContentDescription("Test image", substring = true)
        target.performTouchInput {
            pinch(center - Offset(50f, 0f), center - Offset(300f, 0f), center + Offset(50f, 0f), center + Offset(300f, 0f))
        }
        val zoomed = zoomPercent()

        target.performTouchInput { swipe(center, center + Offset(2000f, 2000f), durationMillis = 300) }
        composeRule.waitForIdle()

        check(zoomPercent() == zoomed)
    }
}
