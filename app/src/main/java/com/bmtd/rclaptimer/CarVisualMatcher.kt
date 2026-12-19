package com.bmtd.rclaptimer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.camera.core.ImageProxy
import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * First-pass offline visual matcher. Uses normalized RGB histograms from the
 * center region of reference photos and the camera frame. The histogram-change
 * detector signals when something moves across the finish line.
 */
class CarVisualMatcher(context: Context, db: GarageDb) {
    data class Match(val name: String, val color: String, val distance: Float)

    private data class Profile(val name: String, val color: String, val feature: FloatArray)

    private val resolver = context.contentResolver
    private val profiles: List<Profile> = loadProfiles(db)
    private var previousFrame: FloatArray? = null

    fun detectPassage(image: ImageProxy): Boolean {
        val feature = frameFeature(image)
        val previous = previousFrame
        previousFrame = feature
        if (previous == null) return false

        var difference = 0f
        for (i in feature.indices) difference += abs(feature[i] - previous[i])
        // Normalized histogram distance. A moving object crossing the ROI
        // changes the distribution; cooldown in MainActivity prevents repeats.
        return difference > 0.22f
    }

    fun identify(image: ImageProxy): Match {
        val feature = frameFeature(image)
        if (profiles.isEmpty()) return Match("Não identificado", "Outra", Float.MAX_VALUE)

        var best: Profile? = null
        var bestDistance = Float.MAX_VALUE
        for (profile in profiles) {
            val distance = distance(feature, profile.feature)
            if (distance < bestDistance) {
                bestDistance = distance
                best = profile
            }
        }
        val selected = best ?: return Match("Não identificado", "Outra", Float.MAX_VALUE)
        return Match(selected.name, selected.color, bestDistance)
    }

    private fun loadProfiles(db: GarageDb): List<Profile> {
        val result = mutableListOf<Profile>()
        db.readableDatabase.rawQuery("SELECT name,color,photos FROM cars ORDER BY id", null).use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0)
                val color = cursor.getString(1)
                val uris = cursor.getString(2).split("\\n").filter { it.isNotBlank() }
                for (uriString in uris) {
                    try {
                        resolver.openInputStream(Uri.parse(uriString))?.use { stream ->
                            val bitmap = BitmapFactory.decodeStream(stream)
                            if (bitmap != null) {
                                result.add(Profile(name, color, bitmapFeature(bitmap)))
                                bitmap.recycle()
                            }
                        }
                    } catch (_: Exception) { }
                }
            }
        }
        return result
    }

    private fun bitmapFeature(bitmap: Bitmap): FloatArray {
        val w = bitmap.width
        val h = bitmap.height
        val left = w / 10
        val top = h / 10
        val right = (w * 9) / 10
        val bottom = (h * 9) / 10
        val hist = FloatArray(24)
        var count = 0
        val stepX = (right - left) / 48.coerceAtLeast(1)
        val stepY = (bottom - top) / 48.coerceAtLeast(1)
        var y = top
        while (y < bottom) {
            var x = left
            while (x < right) {
                addRgb(hist, bitmap.getPixel(x.coerceIn(0, w - 1), y.coerceIn(0, h - 1)))
                count++
                x += stepX.coerceAtLeast(1)
            }
            y += stepY.coerceAtLeast(1)
        }
        normalize(hist, count)
        return hist
    }

    private fun frameFeature(image: ImageProxy): FloatArray {
        val hist = FloatArray(24)
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val width = image.width
        val height = image.height
        // Analyze central horizontal region where the finish line is displayed.
        val xStart = width / 5
        val xEnd = width * 4 / 5
        val yStart = height * 2 / 5
        val yEnd = height * 3 / 5
        var count = 0
        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer
        for (y in yStart until yEnd step 6) {
            for (x in xStart until xEnd step 6) {
                val yi = y * yPlane.rowStride + x * yPlane.pixelStride
                val ui = (y / 2) * uPlane.rowStride + (x / 2) * uPlane.pixelStride
                val vi = (y / 2) * vPlane.rowStride + (x / 2) * vPlane.pixelStride
                if (yi >= yBuffer.limit() || ui >= uBuffer.limit() || vi >= vBuffer.limit()) continue
                val yy = yBuffer.get(yi).toInt() and 0xff
                val uu = (uBuffer.get(ui).toInt() and 0xff) - 128
                val vv = (vBuffer.get(vi).toInt() and 0xff) - 128
                val r = (yy + 1.402 * vv).toInt().coerceIn(0, 255)
                val g = (yy - 0.344136 * uu - 0.714136 * vv).toInt().coerceIn(0, 255)
                val b = (yy + 1.772 * uu).toInt().coerceIn(0, 255)
                addRgb(hist, (r shl 16) or (g shl 8) or b)
                count++
            }
        }
        normalize(hist, count)
        return hist
    }

    private fun addRgb(hist: FloatArray, color: Int) {
        val r = (color shr 16) and 0xff
        val g = (color shr 8) and 0xff
        val b = color and 0xff
        hist[(r * 8) / 256]++
        hist[8 + (g * 8) / 256]++
        hist[16 + (b * 8) / 256]++
    }

    private fun normalize(hist: FloatArray, count: Int) {
        if (count <= 0) return
        for (i in hist.indices) hist[i] /= count.toFloat()
    }

    private fun distance(a: FloatArray, b: FloatArray): Float {
        var sum = 0f
        for (i in a.indices) sum += abs(a[i] - b[i])
        return sum
    }
}
