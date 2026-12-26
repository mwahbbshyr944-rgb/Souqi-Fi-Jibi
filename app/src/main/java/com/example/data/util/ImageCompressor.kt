package com.example.data.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

data class CompressedImageResult(
    val localPath: String,
    val originalSizeKb: Int,
    val compressedSizeKb: Int,
    val sha256Short: String,
)

object ImageCompressor {
    suspend fun compressPickedImage(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1080,
        quality: Int = 72,
    ): CompressedImageResult? = withContext(Dispatchers.IO) {
        try {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext null
            val originalKb = (rawBytes.size / 1024).coerceAtLeast(1)

            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOptions)

            val sampleSize = calculateInSampleSize(boundsOptions, maxDimension, maxDimension)
            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOptions)
                ?: return@withContext null

            val resized = scaleDown(bitmap, maxDimension)
            val outStream = ByteArrayOutputStream()
            resized.compress(Bitmap.CompressFormat.JPEG, quality, outStream)
            val compressedBytes = outStream.toByteArray()
            if (resized !== bitmap) bitmap.recycle()
            resized.recycle()

            val dir = File(context.filesDir, "compressed_media").apply { mkdirs() }
            val outFile = File(dir, "dalal_${UUID.randomUUID().toString().take(8)}.jpg")
            FileOutputStream(outFile).use { it.write(compressedBytes) }

            val digest = MessageDigest.getInstance("SHA-256")
                .digest(compressedBytes)
                .joinToString("") { "%02x".format(it) }
                .take(16)

            CompressedImageResult(
                localPath = outFile.absolutePath,
                originalSizeKb = originalKb,
                compressedSizeKb = (compressedBytes.size / 1024).coerceAtLeast(1),
                sha256Short = digest,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun calculateInSampleSize(
        options: BitmapFactory.Options,
        reqWidth: Int,
        reqHeight: Int,
    ): Int {
        val height = options.outHeight
        val width = options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    private fun scaleDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val newW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val newH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    fun sha256Short(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }.take(16)
    }
}
