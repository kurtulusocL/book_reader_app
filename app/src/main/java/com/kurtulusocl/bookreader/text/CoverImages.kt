package com.kurtulusocl.bookreader.text

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlin.math.max
import kotlin.math.roundToInt

/** Turns image files and renderings into covers that are small enough to keep for every book. */
object CoverImages {

    private const val SAMPLE_STEP = 2

    /** Decodes [bytes] (a JPEG, PNG or similar image) so that its longer edge is at most [maxEdgePx]; null if it is not an image. */
    fun decode(bytes: ByteArray, maxEdgePx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sampleSize * SAMPLE_STEP) >= maxEdgePx) {
            sampleSize *= SAMPLE_STEP
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        return scaleDown(decoded, maxEdgePx)
    }

    /** [bitmap] itself when it is small enough, otherwise a copy whose longer edge is [maxEdgePx]. */
    fun scaleDown(bitmap: Bitmap, maxEdgePx: Int): Bitmap {
        val edge = max(bitmap.width, bitmap.height)
        if (edge <= maxEdgePx) return bitmap
        val scale = maxEdgePx.toFloat() / edge
        val scaled = Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).roundToInt().coerceAtLeast(1),
            (bitmap.height * scale).roundToInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }
}
