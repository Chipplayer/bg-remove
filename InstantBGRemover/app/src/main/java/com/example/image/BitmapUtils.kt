package com.example.image

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class DecodedImage(
    val bitmap: Bitmap,
    val baseName: String,
)

object BitmapUtils {

    private const val DEFAULT_MAX_DIMENSION = 2048

    fun resolveBaseName(context: Context, uri: Uri): String {
        var displayName: String? = null
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            displayName = cursor.getString(idx)
                        }
                    }
                }
            }
        }
        val raw = displayName ?: uri.lastPathSegment ?: "Image_1"
        val stripped = raw.substringAfterLast('/').substringBeforeLast('.').ifBlank { "Image_1" }
        return stripped.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
    }

    fun buildTransparentFileName(baseName: String): String {
        val cleanBase = baseName.removeSuffix("_transparent").ifBlank { "Image_1" }
        return "${cleanBase}_transparent.png"
    }

    fun decodeSampledRotatedBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int = DEFAULT_MAX_DIMENSION,
    ): DecodedImage {
        val resolver = context.contentResolver

        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        } ?: throw IOException("Unable to open image stream")

        val srcWidth = boundsOptions.outWidth
        val srcHeight = boundsOptions.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) {
            throw IOException("Unsupported or corrupted image format")
        }

        val sampleSize = calculateInSampleSize(srcWidth, srcHeight, maxDimension)
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = false
        }

        val sampled = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: throw IOException("Failed to decode image")

        val orientation = resolver.openInputStream(uri)?.use { stream ->
            runCatching {
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        val oriented = applyExifOrientation(sampled, orientation)
        if (oriented !== sampled) {
            sampled.recycle()
        }

        val finalBitmap = scaleDownIfNeeded(oriented, maxDimension)
        if (finalBitmap !== oriented) {
            oriented.recycle()
        }

        val baseName = resolveBaseName(context, uri)
        return DecodedImage(bitmap = finalBitmap, baseName = baseName)
    }

    fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var inSampleSize = 1
        var currentMax = max(width, height)
        while (currentMax / 2 >= maxDimension) {
            inSampleSize *= 2
            currentMax /= 2
        }
        return inSampleSize
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide <= maxDimension) {
            return if (bitmap.config == Bitmap.Config.ARGB_8888) {
                bitmap
            } else {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)
            }
        }
        val scale = maxDimension.toFloat() / maxSide.toFloat()
        val targetW = max(1, (bitmap.width * scale).roundToInt())
        val targetH = max(1, (bitmap.height * scale).roundToInt())
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /**
     * Composites a continuous [0.0f..1.0f] alpha mask onto [source] using bilinear upscaling
     * and edge-preserving soft alpha refinement for natural hair and fine boundary cutouts.
     * Produces a real ARGB_8888 Bitmap with a genuine alpha channel.
     */
    fun applySoftAlphaMask(
        source: Bitmap,
        mask: FloatArray,
        maskWidth: Int,
        maskHeight: Int,
    ): Bitmap {
        require(mask.size >= maskWidth * maskHeight) {
            "Mask size ${mask.size} is smaller than ${maskWidth}x${maskHeight}"
        }

        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val scaleX = if (width > 1) (maskWidth - 1).toFloat() / (width - 1).toFloat() else 0f
        val scaleY = if (height > 1) (maskHeight - 1).toFloat() / (height - 1).toFloat() else 0f

        for (y in 0 until height) {
            val fy = y * scaleY
            val y0 = fy.toInt().coerceIn(0, maskHeight - 1)
            val y1 = min(y0 + 1, maskHeight - 1)
            val dy = fy - y0
            val row0 = y0 * maskWidth
            val row1 = y1 * maskWidth
            val dstRow = y * width

            for (x in 0 until width) {
                val fx = x * scaleX
                val x0 = fx.toInt().coerceIn(0, maskWidth - 1)
                val x1 = min(x0 + 1, maskWidth - 1)
                val dx = fx - x0

                val v00 = mask[row0 + x0]
                val v10 = mask[row0 + x1]
                val v01 = mask[row1 + x0]
                val v11 = mask[row1 + x1]

                val top = v00 + (v10 - v00) * dx
                val bottom = v01 + (v11 - v01) * dx
                val rawAlpha = (top + (bottom - top) * dy).coerceIn(0f, 1f)

                val refinedAlpha = refineEdgeAlpha(rawAlpha)
                val alphaByte = (refinedAlpha * 255f + 0.5f).toInt().coerceIn(0, 255)

                val idx = dstRow + x
                val rgb = pixels[idx] and 0x00FFFFFF
                pixels[idx] = (alphaByte shl 24) or rgb
            }
        }

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setHasAlpha(true)
        output.setPixels(pixels, 0, width, 0, 0, width, height)
        return output
    }

    /**
     * Cleans faint background haze (< 0.04) and locks solid foreground (> 0.94)
     * while preserving smooth continuous alpha values in hair and fine edges.
     */
    private fun refineEdgeAlpha(alpha: Float): Float {
        if (alpha <= 0.04f) return 0f
        if (alpha >= 0.94f) return 1f
        val normalized = (alpha - 0.04f) / (0.94f - 0.04f)
        // Mild S-curve preserves delicate hair translucency while reducing haloing
        return normalized * normalized * (3f - 2f * normalized) * 0.25f + normalized * 0.75f
    }

    fun saveTransparentPngToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
    ): Uri {
        val safeName = if (fileName.endsWith(".png", ignoreCase = true)) fileName else "$fileName.png"
        val resolver = context.contentResolver

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/InstantBGRemover",
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }

            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val itemUri = resolver.insert(collection, values)
                ?: throw IOException("Could not create MediaStore entry")

            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        throw IOException("Failed to encode PNG")
                    }
                } ?: throw IOException("Could not open MediaStore output stream")

                val completedValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(itemUri, completedValues, null, null)
                return itemUri
            } catch (t: Throwable) {
                resolver.delete(itemUri, null, null)
                throw t
            }
        } else {
            @Suppress("DEPRECATION")
            val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val appDir = File(picturesDir, "InstantBGRemover").apply { mkdirs() }
            val outFile = File(appDir, safeName)
            FileOutputStream(outFile).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IOException("Failed to encode PNG")
                }
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(outFile.absolutePath),
                arrayOf("image/png"),
                null,
            )
            return Uri.fromFile(outFile)
        }
    }

    fun createShareablePngUri(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
    ): Uri {
        val safeName = if (fileName.endsWith(".png", ignoreCase = true)) fileName else "$fileName.png"
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        // Clear stale temporary exports so cache remains lean
        exportDir.listFiles()?.forEach { existing ->
            if (existing.name != safeName) {
                existing.delete()
            }
        }
        val file = File(exportDir, safeName)
        FileOutputStream(file).use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                throw IOException("Failed to write shareable PNG")
            }
        }
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    }
}
