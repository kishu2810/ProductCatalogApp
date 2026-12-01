package com.productcatalog.android.ui.annotation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import com.productcatalog.android.R

/** Freehand annotation editor. State and actions come from [AnnotationViewModel]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnotationScreen(
    uiState: AnnotationUiState,
    onStrokeStart: (NormalizedPoint) -> Unit,
    onStrokeMove: (NormalizedPoint) -> Unit,
    onStrokeEnd: () -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onImageLoadFailed: () -> Unit,
    onErrorShown: () -> Unit,
    onSaved: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val requestCancel = { if (uiState.hasUnsavedDrawing) confirmDiscard = true else onCancel() }

    BackHandler(enabled = !uiState.isSaving) { requestCancel() }

    val currentOnSaved by rememberUpdatedState(onSaved)
    LaunchedEffect(uiState.savedImageUri) { uiState.savedImageUri?.let { currentOnSaved(it) } }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            onErrorShown()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Annotate image") },
                navigationIcon = {
                    IconButton(onClick = requestCancel, enabled = !uiState.isSaving) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = "Cancel")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            AnnotationToolbar(
                uiState = uiState,
                onUndo = onUndo,
                onClear = onClear,
                onCancel = requestCancel,
                onSave = onSave,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (uiState.sourceUri.isNullOrBlank()) {
                CenteredMessage("No image to annotate. Choose an image in the product form first.")
            } else {
                DrawingSurface(
                    uiState = uiState,
                    onStrokeStart = onStrokeStart,
                    onStrokeMove = onStrokeMove,
                    onStrokeEnd = onStrokeEnd,
                    onImageLoadFailed = onImageLoadFailed,
                )
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard drawing?") },
            text = { Text("Your strokes will be lost. The original image is kept.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onCancel()
                }) { Text("Discard") }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep drawing") } },
        )
    }
}

/**
 * Shows the image at its own aspect ratio and draws strokes in a canvas of
 * exactly the same size on top, so normalized stroke coordinates map 1:1 onto
 * the image.
 */
@Composable
private fun DrawingSurface(
    uiState: AnnotationUiState,
    onStrokeStart: (NormalizedPoint) -> Unit,
    onStrokeMove: (NormalizedPoint) -> Unit,
    onStrokeEnd: () -> Unit,
    onImageLoadFailed: () -> Unit,
) {
    val painter = rememberAsyncImagePainter(uiState.sourceUri)
    val painterState by painter.state.collectAsState()

    LaunchedEffect(painterState) {
        if (painterState is AsyncImagePainter.State.Error) onImageLoadFailed()
    }

    when (val state = painterState) {
        is AsyncImagePainter.State.Success -> {
            val intrinsic = state.painter.intrinsicSize
            val aspectRatio = if (intrinsic.width > 0f && intrinsic.height > 0f) intrinsic.width / intrinsic.height else 1f
            BoxWithConstraints(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                val containerRatio = maxWidth / maxHeight
                Box(
                    modifier = Modifier.aspectRatio(aspectRatio, matchHeightConstraintsFirst = containerRatio > aspectRatio),
                ) {
                    Image(
                        painter = painter,
                        contentDescription = "Image being annotated",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize(),
                    )
                    StrokeCanvas(
                        strokes = uiState.strokes,
                        activeStroke = uiState.activeStroke,
                        enabled = uiState.hasImage && !uiState.isSaving,
                        onStrokeStart = onStrokeStart,
                        onStrokeMove = onStrokeMove,
                        onStrokeEnd = onStrokeEnd,
                    )
                }
            }
        }

        is AsyncImagePainter.State.Error -> CenteredMessage("Couldn't load this image, so it can't be annotated.")

        else -> CircularProgressIndicator()
    }
}

@Composable
private fun StrokeCanvas(
    strokes: List<Stroke>,
    activeStroke: Stroke?,
    enabled: Boolean,
    onStrokeStart: (NormalizedPoint) -> Unit,
    onStrokeMove: (NormalizedPoint) -> Unit,
    onStrokeEnd: () -> Unit,
) {
    val start by rememberUpdatedState(onStrokeStart)
    val move by rememberUpdatedState(onStrokeMove)
    val end by rememberUpdatedState(onStrokeEnd)

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                // Raw pointer loop instead of detectDragGestures: drawing starts on
                // touch-down (no touch slop), and a tap leaves a dot.
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val width = size.width.toFloat()
                    val height = size.height.toFloat()
                    fun normalize(x: Float, y: Float) = NormalizedPoint.fromPosition(x, y, width, height)

                    normalize(down.position.x, down.position.y)?.let(start)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.historical.forEach { normalize(it.position.x, it.position.y)?.let(move) }
                        normalize(change.position.x, change.position.y)?.let(move)
                        change.consume()
                        if (!change.pressed) break
                    }
                    end()
                }
            },
    ) {
        strokes.forEach { drawAnnotationStroke(it) }
        activeStroke?.let { drawAnnotationStroke(it) }
    }
}

private fun DrawScope.drawAnnotationStroke(stroke: Stroke) {
    val points = stroke.toPixels(size.width, size.height)
    val color = Color(stroke.color)
    val width = stroke.widthPx(size.width)
    when {
        points.isEmpty() -> Unit
        points.size == 1 -> drawCircle(color, radius = width / 2f, center = androidx.compose.ui.geometry.Offset(points[0].first, points[0].second))
        else -> {
            val path = Path().apply {
                moveTo(points[0].first, points[0].second)
                points.drop(1).forEach { (x, y) -> lineTo(x, y) }
            }
            drawPath(path, color, style = DrawStroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
private fun AnnotationToolbar(
    uiState: AnnotationUiState,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    Surface(tonalElevation = 3.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onUndo, enabled = uiState.canUndo) {
                    Icon(painterResource(R.drawable.ic_undo), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Undo")
                }
                TextButton(onClick = onClear, enabled = uiState.canClear) { Text("Clear") }
                Spacer(Modifier.weight(1f))
                Text(
                    text = when (val count = uiState.strokes.size) {
                        0 -> "Draw with your finger"
                        1 -> "1 stroke"
                        else -> "$count strokes"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onCancel, enabled = !uiState.isSaving, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(onClick = onSave, enabled = uiState.canSave, modifier = Modifier.weight(1f)) {
                    if (uiState.isSaving) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.size(8.dp))
                        Text("Saving…")
                    } else {
                        Text("Save")
                    }
                }
            }
        }
    }
}

@Composable
private fun CenteredMessage(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(max = 420.dp),
    )
}
