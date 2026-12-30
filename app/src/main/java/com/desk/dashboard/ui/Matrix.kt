package com.desk.dashboard.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.size
import kotlin.math.abs
import kotlin.math.floor

// Building blocks of the Cells and Dots styles: figures, meters and charts drawn cell by cell.
// Cells uses the square of the app's own 3 x 3 mark, two cells to a stroke, like a flip board;
// Dots uses round dots, one to a stroke. Everything is flat, and cells sit on whole pixels.

/** A set of figures [rows] cells high. */
private class Figures(val rows: Int, val of: Map<Char, List<String>>)

private fun g(s: String) = s.trim().lines().flatMap { l ->
    val (row, n) = l.trim().split(' ').let { it[0] to (it.getOrNull(1)?.toInt() ?: 1) }
    List(n) { row }
}

/** 11 rows, one dot thick, with a slashed zero. */
private val dots = Figures(11, run {
    val six = g(".#####.\n#.....#\n#...... 2\n######.\n#.....# 5\n.#####.")
    mapOf(
        '0' to g(".#####.\n#.....# 2\n#....##\n#...#.#\n#..#..#\n#.#...#\n##....#\n#.....# 2\n.#####."),
        '1' to g("..#..\n.##..\n#.#..\n..#.. 7\n#####"),
        '2' to g(".#####.\n#.....#\n......# 2\n.....#.\n....#..\n...#...\n..#....\n.#.....\n#......\n#######"),
        '3' to g(".#####.\n#.....#\n......# 3\n..####.\n......# 3\n#.....#\n.#####."),
        '4' to g("#....#. 6\n#######\n.....#. 4"),
        '5' to g("#######\n#...... 3\n######.\n......# 4\n#.....#\n.#####."),
        '6' to six,
        '7' to g("#######\n......# 2\n.....#. 2\n....#.. 2\n...#... 4"),
        '8' to g(".#####.\n#.....# 4\n.#####.\n#.....# 4\n.#####."),
        '9' to six.reversed().map { it.reversed() },
        ':' to g(". 3\n#\n. 3\n#\n. 3"),
        '.' to g(". 10\n#"),
        '-' to g(".... 5\n####\n.... 5"),
        '°' to g(".#.\n#.#\n.#.\n... 8"),
        '%' to g("##.....\n##....#\n.....#. 2\n....#..\n...#...\n..#....\n.#..... 2\n#....##\n.....##"),
    )
})

private val figures get() = if (Look.style == Style.DOTS) dots else cells

/** Figures on a 14-row grid, two cells thick. */
private val cells = Figures(14, run {
    val six = g(".######.\n########\n##....##\n##...... 2\n#######.\n########\n##....## 5\n########\n.######.")
    mapOf(
        '0' to g(".######.\n########\n##....## 10\n########\n.######."),
        '1' to g("...##...\n..###...\n.####...\n##.##...\n...##... 8\n######## 2"),
        '2' to g(".######.\n########\n##....##\n......## 2\n.....###\n....###.\n...###..\n..###...\n.###....\n###.....\n##......\n######## 2"),
        '3' to g(".######.\n########\n##....##\n......## 2\n..#####. 2\n......## 4\n##....##\n########\n.######."),
        '4' to g("##...##. 8\n######## 2\n.....##. 4"),
        '5' to g("######## 2\n##...... 3\n#######.\n########\n......## 4\n##....##\n########\n.######."),
        '6' to six,
        '7' to g("######## 2\n......## 2\n.....##. 2\n....##.. 2\n...##... 3\n..##.... 3"),
        '8' to g(".######.\n########\n##....## 3\n.######. 2\n##....## 5\n########\n.######."),
        '9' to six.reversed().map { it.reversed() },
        ':' to g(".. 3\n## 2\n.. 4\n## 2\n.. 3"),
        '.' to g(".. 12\n## 2"),
        '-' to g("..... 6\n##### 2\n..... 6"),
        '°' to g("####\n#..# 2\n####\n.... 10"),
        '%' to g("##...##. 3\n....##.. 3\n...##... 2\n..##.... 3\n.##...## 3"),
    )
})

/** A figure made taller by repeating a row in its upper and its lower half, [by] times each. */
private fun tall(ch: Char, by: Int): List<String>? {
    val g = figures.of[ch] ?: return null
    val (upper, lower) = when (ch) { ':' -> 6 to 7; '4' -> 4 to 12; '°' -> 12 to 13; '-' -> 0 to 13; '.' -> 0 to 1; else -> 4 to 10 }
    return g.flatMapIndexed { i, row -> List(if (i == upper || i == lower) 1 + by else 1) { row } }
}

/** Lit cells of [text], as rows of columns, with two empty columns between figures. */
private fun lit(text: String, by: Int): List<BooleanArray> {
    val drawn = text.mapNotNull { tall(it, by) }
    return List(figures.rows + 2 * by) { r -> drawn.joinToString("..") { it[r] }.map { it == '#' }.toBooleanArray() }
}

fun matrixColumns(text: String) = text.sumOf { (figures.of[it]?.first()?.length ?: 0) + 2 } - 2

/** One cell; round when the user's corners are. [flip] squeezes it as if turning over. */
fun DrawScope.cell(color: Color, x: Float, y: Float, w: Float, h: Float, flip: Float = 1f) {
    val r = if (Look.corners == Corners.SQUARE && Look.style != Style.DOTS) 0f else minOf(w, h) / 2
    val at = Offset(x, y + h * (1 - flip) / 2)
    if (r == 0f) drawRect(color, at, Size(w, h * flip)) else drawRoundRect(color, at, Size(w, h * flip), CornerRadius(r, r * flip))
}

/**
 * [text] in cells as large as fits, at the bottom left. When it changes, only the cells that
 * differ turn over, in a wave from left to right. With [field], the unlit cells of the whole
 * board show faintly, out to the edges of the space, and the figures stretch to its height.
 */
@Composable
fun MatrixText(
    text: String, color: Color, modifier: Modifier = Modifier, sample: String = text, maxPitch: Float = 24f,
    field: Boolean = false, alignment: Alignment = Alignment.BottomStart,
) {
    var from by remember { mutableStateOf(text) }
    var to by remember { mutableStateOf(text) }
    val turn = remember { Animatable(1f) }
    LaunchedEffect(text) {
        if (text == to) return@LaunchedEffect
        from = to; to = text
        turn.snapTo(0f)
        turn.animateTo(1f, tween(900, easing = LinearEasing))
    }
    BoxWithConstraints(modifier.semantics { contentDescription = text }, contentAlignment = alignment) {
        val density = LocalDensity.current
        val cols = matrixColumns(sample)
        // Whole pixels, so every cell and gap is the same size.
        // Where even two pixels each are too many, a fraction, so nothing is cut off.
        val pitch = minOf(constraints.maxWidth / cols.toFloat(), constraints.maxHeight / figures.rows.toFloat(), with(density) { maxPitch.dp2px(this.density) })
            .let { if (it >= 2f) floor(it) else it.coerceAtLeast(1f) }
        val gap = if (pitch < 5f || Look.style == Style.DOTS) 0f else (pitch * 0.16f).coerceAtLeast(1f).let { floor(it + 0.5f) } // too small for gaps: solid
        val fieldCols = if (field) floor((constraints.maxWidth + gap) / pitch).toInt() else cols
        val fieldRows = if (field) floor((constraints.maxHeight + gap) / pitch).toInt() else figures.rows
        val by = if (field) ((fieldRows - figures.rows) / 2).coerceIn(0, 4) else 0
        val before = remember(from, by, Look.style) { lit(from, by) }
        val after = remember(to, by, Look.style) { lit(to, by) }
        Canvas(with(density) { Modifier.size((fieldCols * pitch - gap).toDp(), (fieldRows * pitch - gap).toDp()) }) {
            val off = color.copy(alpha = 0.07f)
            val side = pitch - gap
            val t = turn.value
            for (r in 0 until fieldRows) for (c in 0 until fieldCols) {
                val g = r - (fieldRows - after.size)
                val a = before.getOrNull(g)?.getOrNull(c) == true
                val b = after.getOrNull(g)?.getOrNull(c) == true
                val x = c * pitch
                val y = r * pitch
                if (a == b || t >= 1f) {
                    if (b) cell(color, x, y, side, side) else if (field) cell(off, x, y, side, side)
                } else {
                    val start = 0.65f * (c / fieldCols.toFloat())
                    val f = ((t - start) / 0.35f).coerceIn(0f, 1f)
                    val on = if (f < 0.5f) a else b
                    if (on) cell(color, x, y, side, side, abs(1 - 2 * f)) else if (field) cell(off, x, y, side, side, abs(1 - 2 * f))
                }
            }
        }
    }
}

private fun Float.dp2px(density: Float) = this * density

/** A row of cells filling the width: [count] of them, coloured by [colorAt]. */
@Composable
fun CellStrip(count: Int, modifier: Modifier = Modifier, colorAt: (Int) -> Color) {
    Canvas(modifier) {
        if (count <= 0) return@Canvas
        val pitch = size.width / count
        val gap = (pitch * 0.22f).coerceIn(1f, 3f * density)
        if (Look.style == Style.DOTS) {
            // Round dots, as large as the strip allows.
            val d = minOf(pitch, size.height)
            for (i in 0 until count) drawCircle(colorAt(i), d * 0.48f, Offset((i + 0.5f) * pitch, size.height / 2))
            return@Canvas
        }
        for (i in 0 until count) {
            // Rounded to whole pixels one by one, so the strip still ends exactly at the edge.
            val x = floor(i * pitch)
            val end = floor((i + 1) * pitch) - floor(gap)
            cell(colorAt(i), x, 0f, end - x, size.height)
        }
    }
}

/** A figure in the current style: type in Classic (up to [maxSize]), else cells (up to [maxPitch] dp each). */
@Composable
fun Figure(
    text: String, style: androidx.compose.ui.text.TextStyle, color: Color, modifier: Modifier = Modifier, sample: String = text,
    maxSize: Float = 400f, maxPitch: Float = 24f,
) {
    if (Look.style == Style.CLASSIC) FitText(text, style, color, modifier, sample, maxSize)
    else MatrixText(text, color, modifier, sample, maxPitch)
}

/** [rows] by as many dots as fit, the first [part] of them lit, filled column by column. */
@Composable
fun DotBlock(rows: Int, part: Float, on: Color, off: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val pitch = size.height / rows
        val cols = floor(size.width / pitch).toInt().coerceAtLeast(1)
        val step = if (cols > 1) (size.width - pitch) / (cols - 1) else 0f
        val lit = (part.coerceIn(0f, 1f) * rows * cols + 0.5f).toInt()
        for (c in 0 until cols) for (r in 0 until rows) {
            drawCircle(if (c * rows + r < lit) on else off, pitch * 0.47f, Offset(c * step + pitch / 2, (r + 0.5f) * pitch))
        }
    }
}

/** A small picture in dots: rows of '#' and '.'. */
@Composable
fun DotPicture(rows: List<String>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val pitch = minOf(size.width / rows.maxOf { it.length }, size.height / rows.size)
        val left = (size.width - pitch * rows.maxOf { it.length }) / 2
        rows.forEachIndexed { r, row -> row.forEachIndexed { c, ch -> if (ch == '#') drawCircle(color, pitch * 0.47f, Offset(left + (c + 0.5f) * pitch, (r + 0.5f) * pitch)) } }
    }
}

/** [text] in [style]'s figures even when another style is in use (for choosing one). */
@Composable
fun FigureSample(text: String, style: Style, color: Color, modifier: Modifier = Modifier) {
    val set = if (style == Style.DOTS) dots else cells
    val rows = remember(set, text) { List(set.rows) { r -> text.mapNotNull { set.of[it]?.get(r) }.joinToString("..") } }
    Canvas(modifier.aspectRatio(rows[0].length / set.rows.toFloat())) {
        val pitch = size.height / set.rows
        rows.forEachIndexed { r, row ->
            row.forEachIndexed { c, ch ->
                if (ch != '#') Unit
                else if (style == Style.DOTS) drawCircle(color, pitch * 0.48f, Offset((c + 0.5f) * pitch, (r + 0.5f) * pitch))
                else drawRect(color, Offset(c * pitch, r * pitch), Size(pitch * 0.84f, pitch * 0.84f))
            }
        }
    }
}
