package com.productcatalog.android.data.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.productcatalog.android.ui.annotation.NormalizedPoint
import com.productcatalog.android.ui.annotation.Stroke
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Runs on a device/emulator because it needs real Bitmap decoding, drawing and
 * PNG encoding. Verifies the exported file is a valid image with the strokes
 * burned in, stored in app-private storage.
 */
@RunWith(AndroidJUnit4::class)
class FileAnnotationExporterTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val exporter = FileAnnotationExporter(context)
    private val outputDir = File(context.filesDir, FileAnnotationExporter.DIRECTORY)
    private lateinit var source: File

    @Before
    fun setUp() {
        outputDir.deleteRecursively()
        // 400 x 200 plain white source image.
        source = File(context.cacheDir, "annotation_source.png")
        val bitmap = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @After
    fun tearDown() {
        source.delete()
        outputDir.deleteRecursively()
    }

    @Test
    fun exportWritesAValidPngWithStrokesIntoPrivateStorage() = runTest {
        // Horizontal line across the middle of the image.
        val stroke = Stroke(points = listOf(NormalizedPoint(0.1f, 0.5f), NormalizedPoint(0.9f, 0.5f)))

        val uri = Uri.parse(exporter.export(Uri.fromFile(source).toString(), listOf(stroke)))

        assertEquals("file", uri.scheme)
        val file = File(uri.path!!)
        assertTrue("file should exist", file.isFile)
        assertEquals(outputDir.canonicalPath, file.parentFile!!.canonicalPath)
        assertTrue(file.name.endsWith(".png"))

        val decoded = BitmapFactory.decodeFile(file.path)
        assertNotNull("exported file must decode as an image", decoded)
        assertEquals(400, decoded.width)
        assertEquals(200, decoded.height)
        // On the stroke: red. Away from it: still the original white.
        val onStroke = decoded.getPixel(200, 100)
        assertTrue("expected red, got ${Integer.toHexString(onStroke)}", Color.red(onStroke) > 200 && Color.green(onStroke) < 100)
        assertEquals(Color.WHITE, decoded.getPixel(200, 20))
        // No temp files left behind.
        assertTrue(outputDir.listFiles()!!.none { it.name.endsWith(".tmp") })
    }

    @Test
    fun missingSourceImageFailsWithoutWritingAFile() = runTest {
        try {
            exporter.export(Uri.fromFile(File(context.cacheDir, "does_not_exist.png")).toString(), emptyList())
            fail("expected AnnotationExportException")
        } catch (e: AnnotationExportException) {
            // expected
        }
        assertTrue(outputDir.listFiles().isNullOrEmpty())
    }

    @Test
    fun originalImageIsNeverModified() = runTest {
        val before = source.readBytes()

        exporter.export(Uri.fromFile(source).toString(), listOf(Stroke(points = listOf(NormalizedPoint(0.5f, 0.5f)))))

        assertTrue(before.contentEquals(source.readBytes()))
    }
}
