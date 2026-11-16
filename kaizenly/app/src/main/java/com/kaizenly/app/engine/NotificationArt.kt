package com.kaizenly.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

/**
 * The circular countdown that sits in the ongoing session notification.
 * Blockit draws the same idea by hand (`androidx.emoji2/text/x.T`), a stroke arc on a
 * track with the accent colour; Kaizenly uses its own palette and a plain ring.
 */
object NotificationArt {

    /** Kaizenly accent (ui/theme/Theme.kt) — alpha constants below are 0..255. */
    private const val ACCENT = 0xFF27F24C.toInt()

    private val cache = HashMap<Int, Bitmap>()

    /** [fraction] is the time left, 1.0 = just started, 0.0 = finished. */
    fun sessionRing(context: Context, fraction: Float): Bitmap {
        val percent = (fraction.coerceIn(0f, 1f) * 100).toInt()
        cache[percent]?.let { return it }

        val density = context.resources.displayMetrics.density
        val size = (64 * density).toInt().coerceAtLeast(48)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val stroke = size * 0.11f
        val inset = stroke / 2f + size * 0.05f
        val rect = RectF(inset, inset, size - inset, size - inset)

        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = ACCENT
            alpha = 0x38
        }
        val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = ACCENT
        }
        val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = ACCENT
            alpha = 0x24
        }

        canvas.drawArc(rect, 0f, 360f, false, track)
        if (percent > 0) {
            canvas.drawArc(rect, -90f, 360f * percent / 100f, false, arc)
        }
        canvas.drawCircle(size / 2f, size / 2f, size * 0.28f, core)

        cache[percent] = bitmap
        return bitmap
    }
}
