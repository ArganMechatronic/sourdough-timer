package com.sourdough.timer.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object PhotoStorageHelper {

    const val MAX_IMAGE_EDGE_PX = 1600
    const val JPEG_QUALITY = 88
    private const val BAKE_PHOTOS_DIR = "bake_photos"
    private const val CAMERA_CAPTURES_DIR = "camera_captures"

    fun createCameraCaptureUri(context: Context, serverUuid: String): Pair<Uri, File> {
        val safeId = sanitizeFileSegment(serverUuid)
        val cacheDir = File(context.cacheDir, CAMERA_CAPTURES_DIR).apply { mkdirs() }
        val tempFile = File(cacheDir, "capture_${safeId}_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile
        )
        return uri to tempFile
    }

    suspend fun savePickedOrCapturedPhoto(
        context: Context,
        sourceUri: Uri,
        serverUuid: String
    ): String? = withContext(Dispatchers.IO) {
        val boundsOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        context.contentResolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: return@withContext null

        val rawWidth = boundsOpts.outWidth
        val rawHeight = boundsOpts.outHeight
        if (rawWidth <= 0 || rawHeight <= 0) {
            return@withContext null
        }

        val sampleSize = calculateInSampleSize(rawWidth, rawHeight, MAX_IMAGE_EDGE_PX)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@withContext null

        val orientation = readExifOrientation(context, sourceUri)
        val oriented = applyExifOrientationAndScale(decoded, orientation, MAX_IMAGE_EDGE_PX)

        val photosDir = File(context.filesDir, BAKE_PHOTOS_DIR).apply { mkdirs() }
        val safeId = sanitizeFileSegment(serverUuid)
        val destFile = File(photosDir, "$safeId.jpg")
        val tmpDest = File(photosDir, "$safeId.jpg.tmp")

        try {
            FileOutputStream(tmpDest).use { out ->
                val ok = oriented.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.flush()
                if (!ok) {
                    tmpDest.delete()
                    return@withContext null
                }
            }
            if (destFile.exists()) {
                destFile.delete()
            }
            if (!tmpDest.renameTo(destFile)) {
                tmpDest.copyTo(destFile, overwrite = true)
                tmpDest.delete()
            }
            destFile.absolutePath
        } finally {
            if (oriented !== decoded && !oriented.isRecycled) {
                oriented.recycle()
            }
            if (!decoded.isRecycled) {
                decoded.recycle()
            }
        }
    }

    suspend fun readPhotoBytes(path: String?): ByteArray? = withContext(Dispatchers.IO) {
        val clean = path?.trim().orEmpty()
        if (clean.isEmpty()) return@withContext null
        val file = File(clean)
        if (!file.isFile || !file.canRead()) return@withContext null
        runCatching { file.readBytes().takeIf { it.isNotEmpty() } }.getOrNull()
    }

    suspend fun decodePreviewBitmap(path: String?, maxEdgePx: Int = 1024): Bitmap? =
        withContext(Dispatchers.IO) {
            val clean = path?.trim().orEmpty()
            if (clean.isEmpty()) return@withContext null
            val file = File(clean)
            if (!file.isFile || !file.canRead()) return@withContext null
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxEdgePx)
                }
                BitmapFactory.decodeFile(file.absolutePath, opts)
            }.getOrNull()
        }

    fun decodeBytesSafely(bytes: ByteArray?): Bitmap? {
        if (bytes == null || bytes.isEmpty()) return null
        return runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    fun deletePhotoFile(path: String?) {
        val clean = path?.trim().orEmpty()
        if (clean.isEmpty()) return
        runCatching {
            val file = File(clean)
            if (file.exists() && file.isFile) {
                file.delete()
            }
        }
    }

    fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, maxEdgePx: Int): Int {
        var inSampleSize = 1
        val largest = max(rawWidth, rawHeight)
        while ((largest / inSampleSize) > maxEdgePx * 2) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun readExifOrientation(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifOrientationAndScale(
        bitmap: Bitmap,
        orientation: Int,
        maxEdgePx: Int
    ): Bitmap {
        val matrix = Matrix()
        var swapDims = false
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> {
                matrix.postRotate(90f)
                swapDims = true
            }
            ExifInterface.ORIENTATION_ROTATE_180 -> {
                matrix.postRotate(180f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> {
                matrix.postRotate(270f)
                swapDims = true
            }
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> {
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.postScale(1f, -1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
                swapDims = true
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
                swapDims = true
            }
        }

        val effectiveW = if (swapDims) bitmap.height else bitmap.width
        val effectiveH = if (swapDims) bitmap.width else bitmap.height
        val longest = max(effectiveW, effectiveH)
        if (longest > maxEdgePx && longest > 0) {
            val scale = maxEdgePx.toFloat() / longest.toFloat()
            matrix.postScale(scale, scale)
        }

        if (matrix.isIdentity) {
            return bitmap
        }

        val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (transformed !== bitmap && (transformed.width > maxEdgePx || transformed.height > maxEdgePx)) {
            val maxDim = max(transformed.width, transformed.height)
            val ratio = maxEdgePx.toFloat() / maxDim.toFloat()
            val targetW = (transformed.width * ratio).roundToInt().coerceAtLeast(1)
            val targetH = (transformed.height * ratio).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(transformed, targetW, targetH, true)
            if (scaled !== transformed) {
                transformed.recycle()
            }
            return scaled
        }
        return transformed
    }

    private fun sanitizeFileSegment(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
        return cleaned.ifBlank { "bake_${System.currentTimeMillis()}" }
    }
}
