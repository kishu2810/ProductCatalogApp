package com.productcatalog.android.testutil

import com.productcatalog.android.data.image.AnnotationExporter
import com.productcatalog.android.ui.annotation.Stroke
import kotlinx.coroutines.CompletableDeferred

/** Records export calls; returns a fake file URI or throws [failure]. */
class FakeAnnotationExporter : AnnotationExporter {
    data class Call(val sourceUri: String, val strokes: List<Stroke>)

    val calls = mutableListOf<Call>()
    var failure: Exception? = null
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun export(sourceUri: String, strokes: List<Stroke>): String {
        calls += Call(sourceUri, strokes)
        gate?.await()
        failure?.let { throw it }
        return "file:///data/user/0/app/files/annotations/annotated_${calls.size}.png"
    }
}
