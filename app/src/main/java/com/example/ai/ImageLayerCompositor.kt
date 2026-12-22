package com.example.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Composites editable image layers, performs studio-backdrop alpha removal,
 * and scales images up to 8K resolution.
 */
object ImageLayerCompositor {

    fun computeTargetDimensions(width: Int, height: Int, targetLongEdgePx: Int): Pair<Int, Int> {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        val maxEdge = maxOf(safeW, safeH)
        if (targetLongEdgePx <= 0 || maxEdge >= targetLongEdgePx) {
            return safeW to safeH
        }
        val scale = targetLongEdgePx.toFloat() / maxEdge.toFloat()
        return (safeW * scale).roundToInt().coerceAtLeast(1) to
            (safeH * scale).roundToInt().coerceAtLeast(1)
    }

    fun upscaleBitmapToTarget(bitmap: Bitmap, targetLongEdgePx: Int): Bitmap {
        val (targetW, targetH) = computeTargetDimensions(bitmap.width, bitmap.height, targetLongEdgePx)
        if (targetW == bitmap.width && targetH == bitmap.height) return bitmap
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    fun compositeLayers(layers: List<EditableImageLayer>): Bitmap? {
        val visibleLayers = layers.filter { it.visible && it.opacity > 0.01f }
        if (visibleLayers.isEmpty()) return null
        val outWidth = visibleLayers.maxOf { it.bitmap.width }.coerceAtLeast(1)
        val outHeight = visibleLayers.maxOf { it.bitmap.height }.coerceAtLeast(1)
        val output = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        for (layer in visibleLayers) {
            paint.alpha = (layer.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
            val scaled = if (layer.bitmap.width == outWidth && layer.bitmap.height == outHeight) {
                layer.bitmap
            } else {
                Bitmap.createScaledBitmap(layer.bitmap, outWidth, outHeight, true)
            }
            canvas.drawBitmap(scaled, 0f, 0f, paint)
            if (scaled !== layer.bitmap) {
                scaled.recycle()
            }
        }
        return output
    }

    /**
     * Flood-fills connected border pixels matching the corner background tone to transparent alpha,
     * turning Gemini's clean white/studio cutout backdrop into a true transparent cutout PNG layer.
     */
    fun removeEdgeBackdropToTransparent(source: Bitmap, colorTolerance: Int = 34): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 2 || h <= 2) return source
        val mutable = source.copy(Bitmap.Config.ARGB_8888, true)
        val pixels = IntArray(w * h)
        mutable.getPixels(pixels, 0, w, 0, 0, w, h)

        val corners = intArrayOf(
            pixels[0],
            pixels[w - 1],
            pixels[(h - 1) * w],
            pixels[h * w - 1]
        )
        val bgR = corners.sumOf { Color.red(it) } / 4
        val bgG = corners.sumOf { Color.green(it) } / 4
        val bgB = corners.sumOf { Color.blue(it) } / 4

        fun matchesBg(px: Int): Boolean {
            val dr = abs(Color.red(px) - bgR)
            val dg = abs(Color.green(px) - bgG)
            val db = abs(Color.blue(px) - bgB)
            return dr <= colorTolerance && dg <= colorTolerance && db <= colorTolerance
        }

        val visited = BooleanArray(w * h)
        val queue = ArrayDeque<Int>()
        for (x in 0 until w) {
            if (matchesBg(pixels[x])) {
                visited[x] = true
                queue.add(x)
            }
            val bottom = (h - 1) * w + x
            if (!visited[bottom] && matchesBg(pixels[bottom])) {
                visited[bottom] = true
                queue.add(bottom)
            }
        }
        for (y in 0 until h) {
            val left = y * w
            if (!visited[left] && matchesBg(pixels[left])) {
                visited[left] = true
                queue.add(left)
            }
            val right = y * w + (w - 1)
            if (!visited[right] && matchesBg(pixels[right])) {
                visited[right] = true
                queue.add(right)
            }
        }

        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            pixels[idx] = Color.TRANSPARENT
            val x = idx % w
            val y = idx / w
            if (x > 0) {
                val n = idx - 1
                if (!visited[n] && matchesBg(pixels[n])) {
                    visited[n] = true
                    queue.add(n)
                }
            }
            if (x < w - 1) {
                val n = idx + 1
                if (!visited[n] && matchesBg(pixels[n])) {
                    visited[n] = true
                    queue.add(n)
                }
            }
            if (y > 0) {
                val n = idx - w
                if (!visited[n] && matchesBg(pixels[n])) {
                    visited[n] = true
                    queue.add(n)
                }
            }
            if (y < h - 1) {
                val n = idx + w
                if (!visited[n] && matchesBg(pixels[n])) {
                    visited[n] = true
                    queue.add(n)
                }
            }
        }

        mutable.setPixels(pixels, 0, w, 0, 0, w, h)
        return mutable
    }
}
