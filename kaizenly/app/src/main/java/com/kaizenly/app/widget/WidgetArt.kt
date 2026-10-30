package com.kaizenly.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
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

    /** `WidgetPresetProvider.a()`: API 31+ gap between boxes, 3..8 dp. */
    fun boxGap(heightDp: Int, count: Int, dynamicSpacing: Boolean = true): Float {
        if (!dynamicSpacing) return 8f
        val units = count + if (count < 3) 1 else 0
        return max(3f, min(8f, (heightDp / (units + 1)) * 0.2f))
    }

    /** `WidgetPresetProvider.b()`: width available to the hero timer for each mode. */
    fun presetHeroWidth(contentWidthDp: Float, countdown: Boolean): Float =
        max(1f, (if (countdown) contentWidthDp else contentWidthDp * 0.545f) - 32f)

    /** `WidgetPresetProvider.e()`: usable height of one box. */
    fun boxHeight(heightDp: Int, count: Int, dynamicSpacing: Boolean = true): Float {
        val units = count + if (count < 3) 1 else 0
        return max(1f, (heightDp - boxGap(heightDp, count, dynamicSpacing) * units) / (units + 1))
    }

    /** `WidgetPresetProvider.b()`: vertical inset applied to the add and play icons. */
    fun presetIconVerticalPaddingPx(
        heightDp: Int,
        count: Int,
        density: Float,
        dynamicSpacing: Boolean = true,
    ): Int {
        val boxHeight = boxHeight(heightDp, count, dynamicSpacing)
        val boxHeightPx = (boxHeight * density).roundToInt()
        val iconHeightPx = (max(14f, min(28f, boxHeight * 0.5f)) * density).roundToInt()
        return max(0, (boxHeightPx - iconHeightPx) / 2)
    }

    /** `WidgetPresetProvider.b()`: the source's height- and width-constrained preset text size. */
    fun presetTextSizeSp(
        widthDp: Int,
        heightDp: Int,
        count: Int,
        dynamicSpacing: Boolean = true,
    ): Float {
        val box = boxHeight(heightDp, count, dynamicSpacing)
        val fromHeight = max(1f, box - 2f * clamp(box * 0.14f, 2f, 8f)) / 1.28f
        val halfWidth = max(1f, (widthDp - 8f) / 2.2f)
        val fromWidth = max(1f, halfWidth - 2f * clamp(halfWidth * 0.08f, 4f, 14f)) / 3.1f
        return max(6f, min(24f, min(fromHeight, fromWidth)))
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
     * 0 = quiet (not met yet), 1 = ink (met), 2 = accent (today / repaired core).
     *
     * Geometry is a 1:1 port, including the parts that look odd until you see
     * the source: the week-row pitch is `cell + gap` (`(f11 + f12) * i10 + f`),
     * the row loop stops as soon as a row starts below the bitmap, and when the
     * data needs more weeks than fit, blockit draws one extra row and then fades
     * the stack out with a vertical `DST_OUT` gradient (`d9.e.d`).
     */
    fun streakLayers(widthPx: Int, heightPx: Int, data: Streak, quietAlpha: Int = 150): Array<Bitmap> {
        val w = max(1, widthPx).toFloat()
        val h = max(1, heightPx).toFloat()
        val bitmapWidth = w.toInt()
        val bitmapHeight = h.toInt()

        val quiet = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        val ink = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        val accent = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        val cQuiet = Canvas(quiet)
        val cInk = Canvas(ink)
        val cAccent = Canvas(accent)

        val inset = min(w, h) * 0.09f
        val innerW = w - inset * 2f
        val innerH = h - inset * 2f
        val label = max(0, data.streak).toString()
        val labelCells = (label.length * 4 - 1).toFloat()

        // `c0.d.l()`: first index of the current run (28 when there is none).
        val streakStart = if (data.streak <= 0) {
            28
        } else {
            max(0, 28 - (data.streak + if (data.met.getOrElse(27) { false }) 0 else 1))
        }
        // `c0.d.m()`: weeks to draw = 1, growing while an older week has any day.
        val weeksNeeded = max(weeksWithWork(data.met), ceil(max(0, data.streak) / 7.0).toInt())

        val wide = w >= h * 1.5f
        if (wide) {
            // `d9.e.g` mode 1: number on the left, weeks stacked to its right.
            val cell = min(innerW / (labelCells + 2f + 8.5f), innerH / 5f)
            val gap = cell * 0.25f
            val numberWidth = labelCells * cell
            val numberX = inset + (innerW - (numberWidth + cell * 2f + gap * 6f + cell * 7f)) / 2f
            val numberY = h / 2f - 2.5f * cell
            val gridX = numberX + numberWidth + cell * 2f
            drawNumber(cInk, label, numberX, numberY, cell, data.streak <= 0)

            val rowsCap = max(
                1,
                min(
                    min(weeksNeeded, 4),
                    max(1, floor((innerH + gap) / (cell + gap)).toInt())
                )
            )
            val rows = max(1, min(weeksNeeded, rowsCap))
            val overflow = weeksNeeded > rows
            val gridY = h / 2f - ((rows - 1) * gap + rows * cell) / 2f - (if (overflow) 0.3f * cell else 0f)
            val drawnRows = if (overflow) rows + 1 else rows
            for (i in 0 until drawnRows) {
                val rowY = i * (cell + gap) + gridY
                if (rowY > h) break
                drawWeekRow(
                    cQuiet, cInk, cAccent, data, 28 - (i + 1) * 7,
                    gridX, rowY, cell, gap, quietAlpha, streakStart
                )
            }
            if (overflow) {
                fadeOut(cQuiet, cInk, cAccent, bitmapWidth, bitmapHeight, rows * (cell + gap) + gridY - gap)
            }
        } else {
            // `d9.e.g` mode 2: number on top, weeks below.
            val cellW = innerW / 8.5f
            val gap = cellW * 0.25f
            val numberCell = min(min(innerW / labelCells, cellW * 1.35f), (0.42f * innerH) / 5f)
            val numberHeight = numberCell * 5f
            val numberX = inset + (innerW - labelCells * numberCell) / 2f
            val step = cellW + gap
            val rowsCap = max(
                1,
                min(weeksNeeded, max(1, floor((innerH - numberHeight) / step).toInt()))
            )
            val rows = max(1, min(weeksNeeded, rowsCap))
            val overflow = weeksNeeded > rows
            val blockHeight = numberHeight + step
            val numberY = if (overflow) {
                max(0.4f * inset, h - ((rows + 1) * step + blockHeight))
            } else {
                max(inset, (h - ((rows - 1) * gap + rows * cellW + blockHeight)) / 2f)
            }
            drawNumber(cInk, label, numberX, numberY, numberCell, data.streak <= 0)

            val gridY = numberY + numberHeight + step
            val drawnRows = if (overflow) rows + 1 else rows
            for (i in 0 until drawnRows) {
                val rowY = i * step + gridY
                if (rowY > h) break
                drawWeekRow(
                    cQuiet, cInk, cAccent, data, 28 - (i + 1) * 7,
                    inset, rowY, cellW, gap, quietAlpha, streakStart
                )
            }
            if (overflow) {
                fadeOut(cQuiet, cInk, cAccent, bitmapWidth, bitmapHeight, rows * step + gridY - gap)
            }
        }
        return arrayOf(quiet, ink, accent)
    }

    /** `c0.d.m()`: 1, plus one per older week that has any completed day (max 4). */
    private fun weeksWithWork(met: BooleanArray): Int {
        var weeks = 1
        var index = 1
        while (true) {
            weeks = index
            if (index >= 4) break
            index++
            val span = index * 7
            var any = false
            var i = 28 - span
            while (i < 35 - span) {
                if (met.getOrElse(i) { false }) any = true
                i++
            }
            if (!any) break
        }
        return weeks
    }

    /** `d9.e.a()` without the digit table indirection: the same 3 x 5 tiles. */
    private fun drawNumber(
        canvas: Canvas,
        label: String,
        left: Float,
        top: Float,
        cell: Float,
        dim: Boolean,
    ) {
        val number = numberBitmap(label, cell)
        val bitmapPaint = if (dim) Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = 90 } else null
        canvas.drawBitmap(number, left, top, bitmapPaint)
        number.recycle()
    }

    internal fun numberBitmap(label: String, cell: Float): Bitmap {
        val pixelCell = max(1, cell.roundToInt())
        val number = Bitmap.createBitmap(
            max(1, (label.length * 4 - 1) * pixelCell),
            pixelCell * 5,
            Bitmap.Config.ARGB_8888
        )
        val numberCanvas = Canvas(number)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            style = Paint.Style.FILL
        }
        var cx = 0
        label.forEach { ch ->
            val glyph = glyph(ch) ?: return@forEach
            glyph.forEachIndexed { row, line ->
                line.forEachIndexed { col, bit ->
                    if (bit == '1') {
                        val x = (cx + col) * pixelCell
                        val y = row * pixelCell
                        numberCanvas.drawRect(
                            x.toFloat(),
                            y.toFloat(),
                            (x + pixelCell).toFloat(),
                            (y + pixelCell).toFloat(),
                            paint
                        )
                    }
                }
            }
            cx += 4
        }
        return number
    }

    private fun clamp(value: Float, low: Float, high: Float): Float =
        max(low, min(high, value))

    /** `d9.e.c()`: one week row of seven rounded-agnostic cells. */
    private fun drawWeekRow(
        cQuiet: Canvas,
        cInk: Canvas,
        cAccent: Canvas,
        data: Streak,
        startIndex: Int,
        left: Float,
        top: Float,
        cell: Float,
        gap: Float,
        quietAlpha: Int,
        streakStart: Int,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            style = Paint.Style.FILL
        }
        for (i in 0 until 7) {
            val index = startIndex + i
            val met = if (index < 0 || index >= 28) {
                index < 0 && data.streak >= 28 - index
            } else {
                data.met.getOrElse(index) { false }
            }
            val x = (cell + gap) * i + left
            val rect = RectF(x, top, x + cell, top + cell)
            if (index == 27) {
                paint.alpha = if (met) 255 else quietAlpha
                cAccent.drawRect(rect, paint)
                continue
            }
            if (met) {
                paint.alpha = if (index < streakStart) 110 else 255
                cInk.drawRect(rect, paint)
                val repaired = data.repaired.getOrElse(index) { false }
                if (index in 0..27 && repaired && index >= streakStart) {
                    val clearInset = max(1.5f, 0.09f * cell)
                    val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                    }
                    cInk.drawRect(
                        rect.left + clearInset, rect.top + clearInset,
                        rect.right - clearInset, rect.bottom - clearInset, clear
                    )
                    val core = 0.4f * cell
                    val pad = (cell - core) / 2f
                    paint.alpha = 255
                    cAccent.drawRect(
                        RectF(x + pad, top + pad, x + cell - pad, top + cell - pad), paint
                    )
                }
            } else {
                paint.alpha = if (index < streakStart) 110 else 255
                cQuiet.drawRect(rect, paint)
            }
        }
    }

    /**
     * `d9.e.d()`: vertical `DST_OUT` gradient (clear -> opaque) that cuts the
     * overflowing week rows off softly instead of clipping them hard.
     */
    private fun fadeOut(
        cQuiet: Canvas,
        cInk: Canvas,
        cAccent: Canvas,
        width: Int,
        height: Int,
        from: Float,
    ) {
        if (from < 0f || from >= height) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, from, 0f, height.toFloat(),
                0x00000000, 0xFF000000.toInt(), Shader.TileMode.CLAMP
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        }
        cQuiet.drawRect(0f, from, width.toFloat(), height.toFloat(), paint)
        cInk.drawRect(0f, from, width.toFloat(), height.toFloat(), paint)
        cAccent.drawRect(0f, from, width.toFloat(), height.toFloat(), paint)
    }

    /** dp helper so callers never pass px by mistake. */
    fun dp(density: Float, value: Float): Int = (value * density).roundToInt()
}
