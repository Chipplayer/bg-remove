package com.example.segmentation

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.image.BitmapUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

data class ProcessedCutout(
    val processedBitmap: Bitmap,
    val engineUsed: String,
)

class HybridBackgroundRemover(context: Context) {

    companion object {
        private const val TAG = "HybridBackgroundRemover"
    }

    private val ormbgSegmenter = OrmbgOnnxSegmenter(context.applicationContext)
    private val mlKitSegmenter = MlKitSubjectSegmenter()

    suspend fun removeBackground(
        sourceBitmap: Bitmap,
        onProgress: (Float) -> Unit,
    ): ProcessedCutout = withContext(Dispatchers.Default) {
        onProgress(0.12f)
        coroutineContext.ensureActive()

        val segmentation = try {
            ormbgSegmenter.segment(sourceBitmap, onProgress)
        } catch (ormbgError: Throwable) {
            Log.w(TAG, "ORMBG ONNX unavailable, falling back to on-device ML Kit Subject Segmentation", ormbgError)
            coroutineContext.ensureActive()
            mlKitSegmenter.segment(sourceBitmap, onProgress)
        }

        coroutineContext.ensureActive()
        onProgress(0.88f)

        val transparentBitmap = BitmapUtils.applySoftAlphaMask(
            source = sourceBitmap,
            mask = segmentation.alphaMask,
            maskWidth = segmentation.maskWidth,
            maskHeight = segmentation.maskHeight,
        )

        onProgress(0.98f)
        ProcessedCutout(
            processedBitmap = transparentBitmap,
            engineUsed = segmentation.engineName,
        )
    }

    fun release() {
        ormbgSegmenter.close()
        mlKitSegmenter.close()
    }
}
