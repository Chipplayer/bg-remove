package com.example.segmentation

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.providers.NNAPIFlags
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.FloatBuffer
import java.util.EnumSet
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlin.math.exp

data class SegmentationOutput(
    val alphaMask: FloatArray,
    val maskWidth: Int,
    val maskHeight: Int,
    val engineName: String,
)

/**
 * Native Android adaptation of Kitlibre's client-side ORMBG background removal engine.
 *
 * Kitlibre (MIT License) executes the Apache-2.0 ORMBG IS-Net model via onnxruntime-web.
 * Here we run the identical ORMBG ONNX model natively on Android via ONNX Runtime Android
 * (MIT License) with hardware NNAPI acceleration and XNNPACK/CPU fallback.
 *
 * User images never leave the device.
 */
class OrmbgOnnxSegmenter(private val context: Context) {

    companion object {
        private const val TAG = "OrmbgOnnxSegmenter"
        private const val MODEL_ASSET_NAME = "ormbg_quantized.onnx"
        private const val MODEL_FILE_NAME = "ormbg_quantized.onnx"
        private const val MODEL_URL =
            "https://huggingface.co/onnx-community/ormbg-ONNX/resolve/main/onnx/model_quantized.onnx"
        private const val INPUT_SIZE = 1024
        private const val MIN_VALID_MODEL_BYTES = 1_000_000L
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private var ortEnvironment: OrtEnvironment? = null
    private var ortSession: OrtSession? = null

    suspend fun segment(
        bitmap: Bitmap,
        onProgress: (Float) -> Unit,
    ): SegmentationOutput = withContext(Dispatchers.Default) {
        onProgress(0.18f)
        val modelFile = ensureLocalModelFile { dlProgress ->
            onProgress(0.18f + dlProgress * 0.30f)
        }
        coroutineContext.ensureActive()

        onProgress(0.52f)
        val session = getOrCreateSession(modelFile)
        val env = ortEnvironment ?: OrtEnvironment.getEnvironment().also { ortEnvironment = it }

        val resized = if (bitmap.width == INPUT_SIZE && bitmap.height == INPUT_SIZE) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
        }

        val inputBuffer = try {
            bitmapToNchwFloatBuffer(resized)
        } finally {
            if (resized !== bitmap) {
                resized.recycle()
            }
        }

        coroutineContext.ensureActive()
        onProgress(0.65f)

        val inputName = session.inputNames.first()
        val shape = longArrayOf(1L, 3L, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())

        val mask = OnnxTensor.createTensor(env, inputBuffer, shape).use { inputTensor ->
            session.run(mapOf(inputName to inputTensor)).use { results ->
                val outputTensor = results[0] as OnnxTensor
                extractNormalizedAlphaMask(outputTensor)
            }
        }

        onProgress(0.85f)
        SegmentationOutput(
            alphaMask = mask,
            maskWidth = INPUT_SIZE,
            maskHeight = INPUT_SIZE,
            engineName = "ORMBG (Kitlibre ONNX)",
        )
    }

    private suspend fun ensureLocalModelFile(onDownloadProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
            val cachedFile = File(modelsDir, MODEL_FILE_NAME)
            if (cachedFile.exists() && cachedFile.length() >= MIN_VALID_MODEL_BYTES) {
                return@withContext cachedFile
            }

            // Check if bundled in assets/
            val assetCopied = runCatching {
                context.assets.open(MODEL_ASSET_NAME).use { input ->
                    val tempFile = File(modelsDir, "$MODEL_FILE_NAME.tmp")
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output)
                    }
                    if (tempFile.length() >= MIN_VALID_MODEL_BYTES) {
                        tempFile.renameTo(cachedFile)
                        true
                    } else {
                        tempFile.delete()
                        false
                    }
                }
            }.getOrDefault(false)

            if (assetCopied && cachedFile.exists()) {
                return@withContext cachedFile
            }

            // One-time download & local cache (mirrors Kitlibre's browser IndexedDB caching)
            val request = Request.Builder().url(MODEL_URL).build()
            val tempFile = File(modelsDir, "$MODEL_FILE_NAME.download")
            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Model download HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IOException("Empty model response")
                    val totalBytes = body.contentLength().coerceAtLeast(1L)
                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var downloaded = 0L
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                onDownloadProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                if (tempFile.length() < MIN_VALID_MODEL_BYTES) {
                    throw IOException("Downloaded model is incomplete")
                }
                if (!tempFile.renameTo(cachedFile)) {
                    tempFile.copyTo(cachedFile, overwrite = true)
                    tempFile.delete()
                }
                cachedFile
            } catch (t: Throwable) {
                tempFile.delete()
                throw t
            }
        }

    @Synchronized
    private fun getOrCreateSession(modelFile: File): OrtSession {
        ortSession?.let { return it }
        val env = ortEnvironment ?: OrtEnvironment.getEnvironment().also { ortEnvironment = it }

        // Prefer NNAPI (GPU/NPU/DSP) when supported on API 27+, with optimized CPU fallback
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            try {
                val nnapiOptions = createBaseSessionOptions().apply {
                    addNnapi(EnumSet.of(NNAPIFlags.USE_FP16))
                }
                return env.createSession(modelFile.absolutePath, nnapiOptions).also {
                    ortSession = it
                }
            } catch (t: Throwable) {
                Log.w(TAG, "NNAPI execution provider unavailable, falling back to CPU/XNNPACK", t)
            }
        }

        val cpuOptions = createBaseSessionOptions().apply {
            runCatching { addXnnpack(emptyMap()) }
        }
        return env.createSession(modelFile.absolutePath, cpuOptions).also {
            ortSession = it
        }
    }

    private fun createBaseSessionOptions(): OrtSession.SessionOptions {
        return OrtSession.SessionOptions().apply {
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(2, 4))
            setInterOpNumThreads(1)
        }
    }

    private fun bitmapToNchwFloatBuffer(bitmap: Bitmap): FloatBuffer {
        val pixelCount = INPUT_SIZE * INPUT_SIZE
        val pixels = IntArray(pixelCount)
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)

        val buffer = FloatBuffer.allocate(3 * pixelCount)
        val gOffset = pixelCount
        val bOffset = pixelCount * 2

        for (i in 0 until pixelCount) {
            val p = pixels[i]
            buffer.put(i, ((p shr 16) and 0xFF) / 255.0f)
            buffer.put(gOffset + i, ((p shr 8) and 0xFF) / 255.0f)
            buffer.put(bOffset + i, (p and 0xFF) / 255.0f)
        }
        buffer.rewind()
        return buffer
    }

    private fun extractNormalizedAlphaMask(tensor: OnnxTensor): FloatArray {
        val fb = tensor.floatBuffer
        fb.rewind()
        val count = INPUT_SIZE * INPUT_SIZE
        val raw = FloatArray(count)
        val toRead = minOf(count, fb.remaining())
        fb.get(raw, 0, toRead)

        var minVal = Float.POSITIVE_INFINITY
        var maxVal = Float.NEGATIVE_INFINITY
        for (i in 0 until toRead) {
            val v = raw[i]
            if (v < minVal) minVal = v
            if (v > maxVal) maxVal = v
        }

        val needsSigmoid = minVal < -0.05f || maxVal > 1.05f
        if (needsSigmoid) {
            minVal = Float.POSITIVE_INFINITY
            maxVal = Float.NEGATIVE_INFINITY
            for (i in 0 until toRead) {
                val s = (1.0f / (1.0f + exp(-raw[i].coerceIn(-20f, 20f))))
                raw[i] = s
                if (s < minVal) minVal = s
                if (s > maxVal) maxVal = s
            }
        }

        val range = maxVal - minVal
        if (range > 1e-5f) {
            for (i in 0 until toRead) {
                raw[i] = ((raw[i] - minVal) / range).coerceIn(0f, 1f)
            }
        }
        return raw
    }

    fun close() {
        runCatching { ortSession?.close() }
        ortSession = null
        runCatching { ortEnvironment?.close() }
        ortEnvironment = null
    }
}
