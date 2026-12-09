package com.example.segmentation

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Local on-device fallback segmenter powered by Google ML Kit Subject Segmentation.
 * Used automatically if the ORMBG ONNX model cannot be downloaded on an offline device.
 */
class MlKitSubjectSegmenter {

    private var segmenter: SubjectSegmenter? = null

    private fun getOrCreateClient(): SubjectSegmenter {
        return segmenter ?: SubjectSegmentation.getClient(
            SubjectSegmenterOptions.Builder()
                .enableForegroundConfidenceMask()
                .build(),
        ).also { segmenter = it }
    }

    suspend fun segment(
        bitmap: Bitmap,
        onProgress: (Float) -> Unit,
    ): SegmentationOutput = withContext(Dispatchers.Default) {
        onProgress(0.55f)
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val result = getOrCreateClient().process(inputImage).await()
        onProgress(0.80f)

        val maskBuffer = result.foregroundConfidenceMask
            ?: throw IllegalStateException("Foreground confidence mask was unavailable")
        maskBuffer.rewind()

        val width = bitmap.width
        val height = bitmap.height
        val count = width * height
        val mask = FloatArray(count)
        val toRead = minOf(count, maskBuffer.remaining())
        maskBuffer.get(mask, 0, toRead)

        onProgress(0.85f)
        SegmentationOutput(
            alphaMask = mask,
            maskWidth = width,
            maskHeight = height,
            engineName = "On-Device Subject Segmentation",
        )
    }

    fun close() {
        runCatching { segmenter?.close() }
        segmenter = null
    }
}
