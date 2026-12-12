package com.liq.camera

import android.os.SystemClock
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions

/**
 * Runs on every preview frame:
 *  - measures average brightness (drives the dot-matrix tile)
 *  - when scanning is ON, labels the scene on-device (drives the caption tile)
 */
class SceneAnalyzer(
    private val onLuma: (Float) -> Unit,
    private val onLabels: (List<String>) -> Unit,
    private val isScanning: () -> Boolean,
) : ImageAnalysis.Analyzer {

    private val labeler = ImageLabeling.getClient(
        ImageLabelerOptions.Builder().setConfidenceThreshold(0.6f).build()
    )
    private var lastLabelTime = 0L

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        // Brightness from the Y plane, sparse sampling
        val buffer = image.planes[0].buffer
        var sum = 0L
        var count = 0
        var i = 0
        val limit = buffer.limit()
        while (i < limit) {
            sum += buffer.get(i).toInt() and 0xFF
            count++
            i += 97
        }
        if (count > 0) onLuma((sum.toFloat() / count) / 255f)

        val now = SystemClock.elapsedRealtime()
        val media = image.image
        if (isScanning() && media != null && now - lastLabelTime > 900) {
            lastLabelTime = now
            val input = InputImage.fromMediaImage(media, image.imageInfo.rotationDegrees)
            labeler.process(input)
                .addOnSuccessListener { result ->
                    onLabels(result.sortedByDescending { it.confidence }.map { it.text }.take(3))
                }
                .addOnCompleteListener { image.close() }
        } else {
            image.close()
        }
    }

    fun close() {
        labeler.close()
    }
}
