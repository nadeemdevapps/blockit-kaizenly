package com.kaizenly.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import com.kaizenly.app.ui.components.PixelFont
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Bitmap art for the home-screen widgets.
 *
 * The maths follow blockit's own widget renderer (`d9.e`): 3 x 5 pixel digits with
 * a four-cell advance, a one-cell colon, and a 28-day streak grid where index 27
 * is today. Everything is drawn white on a transparent bitmap and tinted by the
 * RemoteViews layer, exactly like the reference three-layer stack.
 */
object WidgetArt {

    /** Our own 3x5 digit table (same shapes the in-app SquareTimer draws). */
    private fun glyph(ch: Char): Array<String>? = PixelFont.glyphs[ch]

    private fun columns(text: String): Int {
        var cells = 0
        text.forEach { ch ->
            cells += if (ch == ':') 1 else 3
            cells += 1
        }
        return max(1, cells)
    }

    /** Single line timer text, e.g. "15:00" -> cell * columns wide, 5 cells tall. */
    fun timerBitmap(cell: Int, text: String): Bitmap {
        val safeCell = max(1, cell)
        val bmp = Bitmap.createBitmap(
            max(1, columns(text) * safeCell),
            safeCell * 5,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            style = Paint.Style.FILL
        }
        var cx = 0
        text.forEach { ch ->
            val glyph = glyph(ch)
            val width = if (ch == ':') 1 else 3
            glyph?.forEachIndexed { row, line ->
                line.forEachIndexed { col, bit ->
                    if (bit == '1') {
                        val left = (cx + col) * safeCell.toFloat()
                        val top = row * safeCell.toFloat()
                        canvas.drawRect(left, top, left + safeCell, top + safeCell, paint)
                    }
                }
            }
            cx += width + 1
        }
        return bmp
    }

    /**
     * Hour over minute, the "tall" variant `d9.e.g` picks with
     * `min(w/7, h/11) > min(w/17, h/5)`: hours occupy rows 0..4, minutes start at
     * row 6 (one empty row between).
     */
    fun stackedTimerBitmap(cell: Int, text: String): Bitmap {
        val safeCell = max(1, cell)
        val colon = text.indexOf(':')
        val hours = if (colon > 0) text.substring(0, colon) else text
        val minutes = if (colon > 0) text.substring(colon + 1) else ""
        val columnsWide = max(columns(hours), columns(minutes)) - 1
        val bmp = Bitmap.createBitmap(
            max(1, columnsWide * safeCell),
            safeCell * 11,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            style = Paint.Style.FILL
        }
        fun band(part: String, rowOffset: Int, centre: Boolean) {
            if (part.isEmpty()) return
            val width = (columns(part) - 1) * safeCell
            val start = if (centre) (bmp.width - width) / 2f else 0f
            var cx = 0
            part.forEach { ch ->
                val glyph = glyph(ch)
                val chWidth = if (ch == ':') 1 else 3
                glyph?.forEachIndexed { row, line ->
                    line.forEachIndexed { col, bit ->
                        if (bit == '1') {
                            val left = start + (cx + col) * safeCell
                            val top = (rowOffset + row) * safeCell.toFloat()
                            canvas.drawRect(left, top, left + safeCell, top + safeCell, paint)
                        }
                    }
                }
                cx += chWidth + 1
            }
        }
        band(hours, 0, true)
        band(minutes, 6, true)
        return bmp
    }

    /** `WidgetPresetProvider.a()`: gap between the boxes, 3..8 dp. */
    fun boxGap(heightDp: Int, count: Int): Float =
        max(3f, min(8f, (heightDp / (count + if (count < 3) 1 else 0) + 1) * 0.2f))

    /** `WidgetPresetProvider.e()`: usable height of one box. */
    fun boxHeight(heightDp: Int, count: Int): Float {
        val units = count + if (count < 3) 1 else 0
        return max(1f, (heightDp - boxGap(heightDp, count) * units) / (units + 1))
    }

    /** `WidgetPresetProvider.g()`: stacked digits win when they are bigger. */
    fun useStackedDigits(widthDp: Float, heightDp: Float): Boolean =
        min(widthDp / 7f, heightDp / 11f) > min(widthDp / 17f, heightDp / 5f)

    /** `d9.e.h()`: minutes -> mm:ss. */
    fun timerText(minutes: Int): String {
        val safe = max(0, minutes)
        val h = safe / 60
        val m = safe % 60
        return (if (h < 10) "0$h" else "$h") + ":" + (if (m < 10) "0$m" else "$m")
    }

    /**
     * 28 day cells, oldest first, today last. `met` is the per-day target result,
     * `repaired` is a day restored by a parachute, `streak` the current run.
     */
    class Streak(
        val streak: Int,
        val met: BooleanArray,
        val repaired: BooleanArray,
    )

    /**
     * Three layers, identical construction to `d9.e.g` + `d9.e.c`:
     * 0 = quiet (not met yet), 1 = ink (met), 2 = accent (today / repaired inset).
     */
    fun streakLayers(widthPx: Int, heightPx: Int, data: Streak, quietAlpha: Int = 150): Array<Bitmap> {
        val w = max(1, widthPx).toFloat()
        val h = max(1, heightPx).toFloat()
        val quiet = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val ink = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val accent = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val cQuiet = Canvas(quiet)
        val cInk = Canvas(ink)
        val cAccent = Canvas(accent)

        val inset = min(w, h) * 0.09f
        val innerW = w - inset * 2f
        val innerH = h - inset * 2f
        val label = max(0, data.streak).toString()
        val labelColumns = (label.length * 4 - 1).toFloat()

        // `c0.d.l()`: first index of the current streak run, counting from the end.
        val streakStart = 28 - (data.streak + if (data.met.getOrElse(27) { false }) 0 else 1)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        val wide = w >= h * 1.5f
        val cell: Float
        val numberX: Float
        val numberY: Float
        val gridX: Float
        var gridY: Float
        val gap: Float

        if (wide) {
            // mode 1: number left, weeks stacked to its right.
            cell = min(
                innerW / (labelColumns + 2f + 8.5f),
                innerH / 5f
            )
            gap = cell * 0.25f
            val numberWidth = labelColumns * cell
            numberX = inset + max(
                0f,
                (innerW - (numberWidth + cell * 2f + gap * 6f + cell * 7f)) / 2f
            )
            numberY = h / 2f - 2.5f * cell
            gridX = numberX + numberWidth + cell * 2f
            val rowsWanted = max(1, min(4, ceil(max(0, data.streak) / 7.0).toInt()))
            val rowsFit = max(1, floor((innerH + gap) / (cell + gap)).toInt())
            val rows = min(rowsWanted, min(4, rowsFit))
            gridY = h / 2f - (rows * cell + (rows - 1) * gap) / 2f
        } else {
            // mode 2: number centred on top, weeks below.
            val cellW = innerW / 8.5f
            cell = min(min(innerW / labelColumns, cellW * 1.35f), (0.42f * innerH) / 5f)
            gap = cellW * 0.25f
            numberX = inset + (innerW - labelColumns * cell) / 2f
            val numberHeight = cell * 5f
            val rowsWanted = max(1, min(4, ceil(max(0, data.streak) / 7.0).toInt()))
            val rows = max(1, min(rowsWanted, floor((innerH - numberHeight) / (cellW + gap)).toInt().coerceAtLeast(1)))
            val blockHeight = numberHeight + gap + rows * cellW + (rows - 1) * gap
            numberY = inset + max(0f, (innerH - blockHeight) / 2f)
            gridX = inset + (innerW - cellW * 7f) / 2f
            gridY = numberY + numberHeight + gap
        }
        val cellW = if (wide) cell else innerW / 8.5f

        // Number: alpha 90 when the streak is zero, like `d9.e.b`.
        paint.color = 0xFFFFFFFF.toInt()
        paint.alpha = if (data.streak <= 0) 90 else 255
        var cx = numberX
        label.forEach { ch ->
            val glyph = glyph(ch)
            glyph?.forEachIndexed { row, line ->
                line.forEachIndexed { col, bit ->
                    if (bit == '1') {
                        val left = cx + col * cell
                        val top = numberY + row * cell
                        cInk.drawRect(left, top, left + cell, top + cell, paint)
                    }
                }
            }
            cx += cell * 4f
        }

        val rows = if (wide) {
            max(1, min(4, floor((innerH + gap) / (cell + gap)).toInt()))
        } else {
            max(1, min(4, floor((innerH - cell * 5f) / (cellW + gap)).toInt().coerceAtLeast(1)))
        }
        // Current week is drawn first (top row), oldest week last, like the source loop.
        for (row in 1..rows) {
            val base = 28 - row * 7
            val rowY = gridY + (row - 1) * (cellW + gap)
            for (col in 0 until 7) {
                val index = base + col
                if (index < 0 || index >= 28) continue
                val left = gridX + col * cellW
                val rect = RectF(left, rowY, left + cellW, rowY + cellW)
                val complete = data.met.getOrElse(index) { false }
                val repaired = data.repaired.getOrElse(index) { false }
                if (index == 27) {
                    // today always lives on the accent layer
                    paint.color = 0xFFFFFFFF.toInt()
                    paint.alpha = if (complete) 255 else quietAlpha
                    cAccent.drawRect(rect, paint)
                } else if (complete) {
                    paint.color = 0xFFFFFFFF.toInt()
                    paint.alpha = if (index < streakStart) 110 else 255
                    cInk.drawRect(rect, paint)
                    if (repaired && index >= streakStart) {
                        val clear = Paint(Paint.ANTI_ALIAS_FLAG)
                        clear.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                        cInk.drawRect(rect, clear)
                        val inner = cellW * 0.3f
                        val innerRect = RectF(
                            rect.left + inner, rect.top + inner,
                            rect.right - inner, rect.bottom - inner
                        )
                        paint.color = 0xFFFFFFFF.toInt()
                        paint.alpha = 255
                        cAccent.drawRect(innerRect, paint)
                    }
                } else {
                    // Quiet cells are tinted at 16 % by the layer itself, so the bitmap
                    // only dims the pre-streak ones (alpha 110), like `d9.e.c`.
                    paint.color = 0xFFFFFFFF.toInt()
                    paint.alpha = if (index < streakStart) 110 else 255
                    cQuiet.drawRect(rect, paint)
                }
            }
        }
        return arrayOf(quiet, ink, accent)
    }

    /** dp helper so callers never pass px by mistake. */
    fun dp(density: Float, value: Float): Int = (value * density).roundToInt()
}
