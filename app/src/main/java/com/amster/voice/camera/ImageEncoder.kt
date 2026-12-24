package com.amster.voice.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.net.Uri
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Resizes and compresses CameraX frames and gallery photos into crisp, compact
 * JPEG blobs ideal for Gemini Live API streaming (~768px max edge, quality 72).
 */
object ImageEncoder {

    fun imageProxyToJpeg(
        image: ImageProxy,
        maxDimension: Int = 768,
        quality: Int = 70
    ): ByteArray? {
        return try {
            val nv21 = yuv420ToNv21(image)
            val yuv = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
            val rawOut = ByteArrayOutputStream()
            yuv.compressToJpeg(Rect(0, 0, image.width, image.height), 85, rawOut)
            val bytes = rawOut.toByteArray()
            val rawBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null

            val rotated = rotateBitmap(rawBitmap, image.imageInfo.rotationDegrees.toFloat())
            if (rotated !== rawBitmap) rawBitmap.recycle()

            val scaled = scaleDown(rotated, maxDimension)
            if (scaled !== rotated) rotated.recycle()

            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            scaled.recycle()
            out.toByteArray()
        } catch (_: Throwable) {
            null
        }
    }

    fun uriToJpeg(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1024,
        quality: Int = 80
    ): ByteArray? {
        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            val raw = input.use { BitmapFactory.decodeStream(it) } ?: return null
            val scaled = scaleDown(raw, maxDimension)
            if (scaled !== raw) raw.recycle()
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            scaled.recycle()
            out.toByteArray()
        } catch (_: Throwable) {
            null
        }
    }

    private fun scaleDown(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / largest.toFloat()
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private fun rotateBitmap(bitmap: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun yuv420ToNv21(image: ImageProxy): ByteArray {
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val width = image.width
        val height = image.height
        val ySize = width * height
        val uvSize = width * height / 2
        val nv21 = ByteArray(ySize + uvSize)

        // Copy Y plane row by row honoring rowStride
        val yBuffer = yPlane.buffer
        val yRowStride = yPlane.rowStride
        var pos = 0
        for (row in 0 until height) {
            yBuffer.position(row * yRowStride)
            yBuffer.get(nv21, pos, width)
            pos += width
        }

        // Copy V and U interleaved for NV21
        val vBuffer = vPlane.buffer
        val uBuffer = uPlane.buffer
        val uvRowStride = vPlane.rowStride
        val uvPixelStride = vPlane.pixelStride
        val chromaHeight = height / 2
        val chromaWidth = width / 2

        for (row in 0 until chromaHeight) {
            val rowOffset = row * uvRowStride
            for (col in 0 until chromaWidth) {
                val idx = rowOffset + col * uvPixelStride
                nv21[pos++] = vBuffer.get(idx)
                nv21[pos++] = uBuffer.get(idx)
            }
        }
        return nv21
    }
}
