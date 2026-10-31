package com.kaizenly.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 3 x 5 tile font, the same construction the live app uses for its timer.
 * Every glyph is three columns and five rows; "1" means a filled tile.
 */
object PixelFont {
    val glyphs: Map<Char, Array<String>> = mapOf(
        '0' to arrayOf("111", "101", "101", "101", "111"),
        '1' to arrayOf("001", "001", "001", "001", "001"),
        '2' to arrayOf("111", "001", "111", "100", "111"),
        '3' to arrayOf("111", "001", "111", "001", "111"),
        '4' to arrayOf("101", "101", "111", "001", "001"),
        '5' to arrayOf("111", "100", "111", "001", "111"),
        '6' to arrayOf("111", "100", "111", "101", "111"),
        '7' to arrayOf("111", "001", "001", "001", "001"),
        '8' to arrayOf("111", "101", "111", "101", "111"),
        '9' to arrayOf("111", "101", "111", "001", "111"),
        ':' to arrayOf("000", "010", "000", "010", "000"),
        'K' to arrayOf("101", "101", "110", "101", "101"),
        'A' to arrayOf("010", "101", "111", "101", "101"),
        'I' to arrayOf("111", "010", "010", "010", "111"),
        'Z' to arrayOf("111", "001", "010", "100", "111"),
        'E' to arrayOf("111", "100", "110", "100", "111"),
        'N' to arrayOf("101", "111", "111", "111", "101"),
        'L' to arrayOf("100", "100", "100", "100", "111"),
        'Y' to arrayOf("101", "101", "010", "010", "010"),
    )

    fun width(chars: CharSequence, letterGapCells: Float = 0f): Float {
        var cells = 0f
        chars.forEachIndexed { i, c ->
            if (c == ' ') {
                cells += 2f
                return@forEachIndexed
            }
            cells += 3f
            if (i != chars.lastIndex) cells += letterGapCells
        }
        return cells
    }
}

/**
 * Variable-width tile alphabet used by `it.mirko.widget.display.TileDisplay` for
 * the DONE / SOS words inside the timer glass (verified `n9.d` glyph strings).
 * Cells are drawn edge to edge, exactly like the reference display, so a glyph
 * is one solid block of pixels rather than separate squares.
 */
object TileFont {
    val glyphs: Map<Char, Array<String>> = mapOf(
        'D' to arrayOf("110", "101", "101", "101", "110"),
        'O' to arrayOf("111", "101", "101", "101", "111"),
        'N' to arrayOf("1001", "1101", "1011", "1001", "1001"),
        'E' to arrayOf("111", "100", "111", "100", "111"),
        'S' to arrayOf("111", "100", "111", "001", "111"),
        'K' to arrayOf("101", "101", "110", "101", "101"),
    )

    fun glyph(ch: Char): Array<String>? = glyphs[ch]

    // `n9.f.c()`: every glyph is followed by one empty column, so the word width is
    // sum(width + 1) - 1. Without it the letters merge into one blob.
    fun columns(text: CharSequence): Int =
        text.sumOf { (glyph(it)?.firstOrNull()?.length ?: 3) + 1 } - 1
}

/**
 * Draws a word (DONE / SOS) in the tile alphabet: `cell = min(w / columns, h / 5)`
 * and the whole word centred in the box, with no gaps between the cells.
 *
 * [appear] runs 0..1 over 250 ms and drives `TileDisplay.c()`: every cell pops
 * from scale 0 to 1 in 150 ms after its own 0..100 ms hash delay.
 */
@Composable
fun TileWord(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    appear: Float = 1f,
) {
    Canvas(modifier = modifier) {
        val columns = TileFont.columns(text)
        if (columns <= 0 || size.width <= 0f || size.height <= 0f) return@Canvas
        val cell = kotlin.math.floor(minOf(size.width / columns, size.height / 5f))
        if (cell <= 0f) return@Canvas
        var x = (size.width - cell * columns) / 2f
        val top = (size.height - cell * 5f) / 2f
        val bleed = 0.6f
        text.forEach { ch ->
            val glyph = TileFont.glyph(ch) ?: return@forEach
            glyph.forEachIndexed { row, line ->
                line.forEachIndexed { col, bit ->
                    if (bit == '1') {
                        val cx = x + col * cell
                        val cy = top + row * cell
                        val delay = cellDelay(cx, cy)
                        val scale = ((appear * 250f - delay) / 150f).coerceIn(0f, 1f)
                        if (scale > 0f) {
                            val w = (cell + bleed) * scale
                            val h = (cell + bleed) * scale
                            drawRect(
                                color = color,
                                topLeft = Offset(
                                    cx + ((cell + bleed) - w) / 2f,
                                    cy + ((cell + bleed) - h) / 2f
                                ),
                                size = Size(w, h)
                            )
                        }
                    }
                }
            }
            // `f.c()` advances by glyph width + 1 column (the letter gap).
            x += (glyph.first().length + 1) * cell
        }
    }
}

/** `TileDisplay.d(x, y)`: a stable 0..100 ms delay derived from the tile position. */
private fun cellDelay(x: Float, y: Float): Float {
    val a = Math.round(x) * 73856093
    val b = Math.round(y) * 19349663
    val h = (a xor b) ushr 8 and 65535
    return h / 65535f * 100f
}

/**
 * The countdown exactly like `it.mirko.widget.numbers.SquareNumber` draws it:
 * four 3x5 digits built from solid, gap-free square cells, a colon made of two
 * cells in the middle column (rows 1 and 3), one-cell gaps between the hour
 * digits and between the minute digits, and no gap around the colon.
 *
 * Geometry is `HomeActivity.a1()` -> `F(int)`:
 * `cell = floor(min((w - 28dp) / 17, (h - 8dp) / 5))` dp, then every glyph is
 * `3 x cell` wide and `5 x cell` tall, centred in the timer container.
 */
@Composable
fun SquareTimer(
    minutes: Int,
    color: Color,
    separatorColor: Color,
    modifier: Modifier = Modifier,
) {
    val text = "%02d%02d".format((minutes / 60).coerceIn(0, 99), (minutes % 60).coerceIn(0, 99))
    BoxWithConstraints(modifier) {
        val widthDp = maxWidth.value.takeIf { it.isFinite() } ?: 0f
        val heightDp = maxHeight.value.takeIf { it.isFinite() } ?: 0f
        val cellDp = floor(min((widthDp - 28f) / 17f, (heightDp - 8f) / 5f)).coerceAtLeast(1f)
        Canvas(Modifier.fillMaxSize()) {
            val cell = cellDp.dp.toPx().roundToInt().toFloat()
            var x = ((size.width - cell * 17f) / 2f).roundToInt().toFloat()
            val top = ((size.height - cell * 5f) / 2f).roundToInt().toFloat()
            drawTimeDigit(text[0], x, top, cell, color)
            x += cell * 4f
            drawTimeDigit(text[1], x, top, cell, color)
            x += cell * 3f
            // `timerSeparator.e()`: the two middle cells of rows 1 and 3.
            drawRect(color = separatorColor, topLeft = Offset(x + cell, top + cell), size = Size(cell, cell))
            drawRect(color = separatorColor, topLeft = Offset(x + cell, top + cell * 3f), size = Size(cell, cell))
            x += cell * 3f
            drawTimeDigit(text[2], x, top, cell, color)
            x += cell * 4f
            drawTimeDigit(text[3], x, top, cell, color)
        }
    }
}

/** One `SquareNumber` digit: 3x5 solid cells, no gaps between them. */
private fun DrawScope.drawTimeDigit(
    digit: Char,
    left: Float,
    top: Float,
    cell: Float,
    color: Color,
) {
    val glyph = PixelFont.glyphs[digit] ?: return
    glyph.forEachIndexed { row, line ->
        line.forEachIndexed { col, bit ->
            if (bit == '1') {
                drawRect(
                    color = color,
                    topLeft = Offset(left + col * cell, top + row * cell),
                    size = Size(cell, cell)
                )
            }
        }
    }
}

/**
 * Draws a 3x5 tile number with clear gaps between the tiles, exactly like the
 * big countdown in the reference app. The colon is drawn dimmer.
 */
@Composable
fun PixelNumber(
    text: String,
    height: Dp,
    color: Color,
    separatorColor: Color = color.copy(alpha = 0.7f),
    modifier: Modifier = Modifier,
    tileGap: Float = 0.16f,
) {
    Canvas(modifier = modifier.height(height)) {
        if (text.isEmpty()) return@Canvas
        val cell = size.height / 5f
        val blockWidth = PixelFont.width(text) * cell
        var x = (size.width - blockWidth) / 2f
        text.forEach { ch ->
            val glyph = PixelFont.glyphs[ch] ?: return@forEach
            val paint = if (ch == ':') separatorColor else color
            glyph.forEachIndexed { row, line ->
                line.forEachIndexed { col, bit ->
                    if (bit == '1') {
                        val gap = cell * tileGap
                        drawRect(
                            color = paint,
                            topLeft = Offset(x + col * cell + gap / 2f, row * cell + gap / 2f),
                            size = Size(cell - gap, cell - gap)
                        )
                    }
                }
            }
            x += 3f * cell
        }
    }
}

/**
 * The Kaizenly wordmark, drawn in the app's own tile alphabet. The centre of the
 * Z carries the brand accent, a deliberate nod to the little orange block in the
 * reference mark without reusing any of its assets.
 */
@Composable
fun PixelWordmark(
    modifier: Modifier = Modifier,
    height: Dp = 22.dp,
    color: Color,
    accent: Color,
    text: String = "KAIZENLY",
    letterGapCells: Float = 0.5f,
) {
    Canvas(modifier = modifier.height(height)) {
        val cell = size.height / 5f
        val blockWidth = PixelFont.width(text, letterGapCells = letterGapCells) * cell
        var x = (size.width - blockWidth) / 2f
        text.forEachIndexed { index, ch ->
            val glyph = PixelFont.glyphs[ch] ?: return@forEachIndexed
            glyph.forEachIndexed { row, line ->
                line.forEachIndexed { col, bit ->
                    if (bit == '1') {
                        val gap = cell * 0.14f
                        val accentTile = ch == 'Z' && row == 2 && col == 1
                        drawRect(
                            color = if (accentTile) accent else color,
                            topLeft = Offset(x + col * cell + gap / 2f, row * cell + gap / 2f),
                            size = Size(cell - gap, cell - gap)
                        )
                    }
                }
            }
            x += 3f * cell
            if (index != text.lastIndex) x += cell * letterGapCells
        }
    }
}
