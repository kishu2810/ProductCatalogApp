package com.productcatalog.android.ui.imageviewer

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import com.productcatalog.android.R
import kotlin.math.roundToInt

/**
 * Full-screen image with pinch-to-zoom, panning (when zoomed), double-tap zoom
 * and a Reset button. Gestures live on this dedicated screen so they never
 * compete with list scrolling or swipe-to-delete.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageViewerScreen(
    imageUri: String,
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var scale by rememberSaveable { mutableStateOf(1f) }
    var offsetX by rememberSaveable { mutableStateOf(0f) }
    var offsetY by rememberSaveable { mutableStateOf(0f) }
    val transform = ZoomTransform(scale, offsetX, offsetY)
    val apply = { t: ZoomTransform ->
        scale = t.scale
        offsetX = t.offsetX
        offsetY = t.offsetY
    }

    var container by remember { mutableStateOf(Dimensions(0f, 0f)) }
    val painter = rememberAsyncImagePainter(imageUri)
    val painterState by painter.state.collectAsState()
    val intrinsic = (painterState as? AsyncImagePainter.State.Success)?.painter?.intrinsicSize
    val content = intrinsic
        ?.takeIf { it.width > 0f && it.height > 0f }
        ?.let { container.fit(Dimensions(it.width, it.height)) }
        ?: container

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (transform.isIdentity) "Pinch or double-tap to zoom" else "${(scale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(onClick = { apply(ZoomMath.reset()) }, enabled = !transform.isIdentity) {
                        Text("Reset zoom")
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .clipToBounds()
                .onSizeChanged { size ->
                    val new = Dimensions(size.width.toFloat(), size.height.toFloat())
                    if (new != container) {
                        container = new
                        apply(ZoomMath.reset()) // e.g. rotation: start again from a clean fit
                    }
                }
                .pointerInput(content, container) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        apply(
                            ZoomMath.applyGesture(
                                current = ZoomTransform(scale, offsetX, offsetY),
                                centroidX = centroid.x,
                                centroidY = centroid.y,
                                panX = pan.x,
                                panY = pan.y,
                                zoom = zoom,
                                container = container,
                                content = content,
                            ),
                        )
                    }
                }
                .pointerInput(content, container) {
                    detectTapGestures(
                        onDoubleTap = { tap ->
                            apply(ZoomMath.doubleTap(ZoomTransform(scale, offsetX, offsetY), tap.x, tap.y, container, content))
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            when (painterState) {
                is AsyncImagePainter.State.Error -> Text("Couldn't load this image.")
                is AsyncImagePainter.State.Success -> Image(
                    painter = painter,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { contentDescription = "$title, zoom ${(scale * 100).roundToInt()} percent" }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                            translationY = offsetY
                        },
                )

                else -> CircularProgressIndicator()
            }
        }
    }
}
