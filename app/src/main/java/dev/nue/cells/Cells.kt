// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.cells

import dev.nue.glass.SectionBackground
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.roundToInt

enum class CellAlign { LEFT, CENTER, RIGHT }

/** How what is in a cell stands there. Null takes what the rest of the home screen uses. */
data class CellStyle(
    val align: CellAlign = CellAlign.LEFT,
    /** From the top of the cell (0) to the bottom (1000). */
    val down: Int = 500,
    val side: Int? = null,
    val icon: Int? = null,
    val space: Int? = null,
    val columns: Int? = null,
    /** The background fills the cell instead of going round what is in it. */
    val fill: Boolean = false,
    /** A background of its own; null shares the one of its kind. */
    val look: SectionBackground? = null,
)

/** One area of the home screen, in ten-thousandths of its width and height. */
data class Cell(
    val id: Int, val left: Int, val top: Int, val right: Int, val bottom: Int,
    val items: List<String> = emptyList(), val style: CellStyle = CellStyle(),
) {
    val width get() = right - left
    val height get() = bottom - top
    fun has(x: Int, y: Int) = x in left until right && y in top until bottom
}

/** The part of a line between cells that can move without disturbing any others. */
data class Wall(val upright: Boolean, val at: Int, val from: Int, val to: Int, val before: Set<Int>, val after: Set<Int>)

/**
 * The home screen as cells that cover it without gaps. There is no tree of divisions behind them:
 * any two that make a rectangle together can be joined, however they came about.
 */
data class Cells(val list: List<Cell>) {
    operator fun get(id: Int): Cell? = list.firstOrNull { it.id == id }
    fun at(x: Int, y: Int): Cell? = list.firstOrNull { it.has(x.coerceIn(0, FULL - 1), y.coerceIn(0, FULL - 1)) }
    fun holding(token: String): Cell? = list.firstOrNull { token in it.items }
    fun change(id: Int, by: (Cell) -> Cell) = Cells(list.map { if (it.id == id) by(it) else it })

    /**
     * Divides a cell along [at], [upright] or across. [centerOf] says where a thing is along the
     * way being divided; one not on show goes with the thing before it. The first half keeps the
     * cell's id unless everything is in the other.
     */
    fun split(id: Int, upright: Boolean, at: Int, centerOf: (String) -> Int?): Cells? {
        val cell = get(id) ?: return null
        if (at <= (if (upright) cell.left else cell.top) || at >= (if (upright) cell.right else cell.bottom)) return null
        var last = cell.items.firstNotNullOfOrNull(centerOf) ?: 0
        val (first, second) = cell.items.partition { token -> last = centerOf(token) ?: last; last < at }
        val new = list.maxOf { it.id } + 1
        val moves = first.isEmpty() && second.isNotEmpty()
        val a = if (upright) cell.copy(right = at) else cell.copy(bottom = at)
        val b = if (upright) cell.copy(left = at) else cell.copy(top = at)
        return Cells(list.flatMap {
            if (it.id != id) listOf(it)
            else listOf(a.copy(id = if (moves) new else id, items = first), b.copy(id = if (moves) id else new, items = second))
        })
    }

    /** Null when the two do not make a rectangle. Apps side by side are read line by line. */
    fun join(one: Int, other: Int): Cells? {
        if (one == other) return null
        val (a, b) = listOf(get(one) ?: return null, get(other) ?: return null).sortedWith(compareBy({ it.top }, { it.left }))
        val beside = a.top == b.top && a.bottom == b.bottom && a.right == b.left
        val stacked = a.left == b.left && a.right == b.right && a.bottom == b.top
        if (!beside && !stacked) return null
        val items = if (beside && (a.items + b.items).none(::isBlock)) {
            (0 until maxOf(a.items.size, b.items.size)).flatMap { listOfNotNull(a.items.getOrNull(it), b.items.getOrNull(it)) }
        } else a.items + b.items
        val kept = if (a.items.isEmpty() && b.items.isNotEmpty()) b else a
        val joined = kept.copy(left = a.left, top = a.top, right = b.right, bottom = b.bottom, items = items)
        return Cells(list.mapNotNull { if (it.id == a.id) joined else if (it.id == b.id) null else it })
    }

    fun walls(): List<Wall> = listOf(true, false).flatMap { upright ->
        fun Cell.end() = if (upright) right else bottom
        fun Cell.start() = if (upright) left else top
        fun Cell.from() = if (upright) top else left
        fun Cell.to() = if (upright) bottom else right
        list.map { it.end() }.distinct().filter { it < FULL }.flatMap { line ->
            val before = list.filter { it.end() == line }.sortedBy { it.from() }
            val after = list.filter { it.start() == line }.sortedBy { it.from() }
            val walls = ArrayList<Wall>()
            var i = 0
            var j = 0
            while (i < before.size && j < after.size) {
                val i0 = i
                val j0 = j
                while (before[i].to() != after[j].to()) if (before[i].to() < after[j].to()) i++ else j++
                walls += Wall(
                    upright, line, before[i0].from(), before[i].to(),
                    before.subList(i0, i + 1).map { it.id }.toSet(), after.subList(j0, j + 1).map { it.id }.toSet(),
                )
                i++; j++
            }
            walls
        }
    }

    /** How far [wall] can go before a cell beside it is as small as [least] lets it be. It is never pushed from where it is. */
    fun range(wall: Wall, least: (Cell) -> Int): IntRange {
        val low = wall.before.mapNotNull(::get).maxOf { (if (wall.upright) it.left else it.top) + least(it) }
        val high = wall.after.mapNotNull(::get).minOf { (if (wall.upright) it.right else it.bottom) - least(it) }
        return minOf(low, wall.at)..maxOf(high, wall.at)
    }

    fun move(wall: Wall, to: Int): Cells = Cells(list.map {
        when (it.id) {
            in wall.before -> if (wall.upright) it.copy(right = to) else it.copy(bottom = to)
            in wall.after -> if (wall.upright) it.copy(left = to) else it.copy(top = to)
            else -> it
        }
    })

    /** Onto another wall's line if one is near, so that things line up, and otherwise onto a fine grid. */
    fun snap(at: Int, upright: Boolean, near: Int, except: Int? = null): Int =
        list.map { if (upright) it.left else it.top }.filter { it != 0 && it != except && abs(it - at) <= near }.minByOrNull { abs(it - at) }
            ?: (if (upright) FULL / COLUMNS else FULL / ROWS).let { step -> ((at + step / 2) / step * step).coerceIn(step, FULL - step) }

    fun without(token: String) = Cells(list.map { if (token in it.items) it.copy(items = it.items - token) else it })

    /** Takes [token] out of wherever it is and puts it in [id] before the thing now at [index]. */
    fun put(token: String, id: Int, index: Int): Cells {
        val target = get(id) ?: return this
        val before = target.items.take(index.coerceIn(0, target.items.size)).count { it != token }
        return Cells(list.map { cell ->
            val left = cell.items - token
            if (cell.id == id) cell.copy(items = left.take(before) + token + left.drop(before)) else if (left.size != cell.items.size) cell.copy(items = left) else cell
        })
    }

    /**
     * Gives everything in [present] a cell: [target] if there is one, else an empty one for a
     * widget or the clock, else the last with apps in it. What is missing now keeps its place, as
     * it can come back: music starts, or a group shows only on some Wi-Fi.
     */
    fun with(present: List<String>, target: Int?): Cells {
        var now = this
        val placed = list.flatMap { it.items }.flatMap(::widgetsIn).toSet()
        present.filter { token -> widgetsIn(token).any { it !in placed } }.forEach { token ->
            // It is as large as its cell, so with none free it gets half of the largest that has no widget.
            if (token == RECENTS && target == null && now.list.none { it.items.isEmpty() }) {
                val large = now.list.filter { cell -> cell.items.none(::fills) }.maxByOrNull { it.width.toLong() * it.height }
                if (large != null) now = now.split(large.id, upright = false, (large.top + large.bottom) / 2) { FULL } ?: now
            }
            val cell = target?.let(now::get)
                ?: now.list.firstOrNull { isBlock(token) && it.items.isEmpty() }
                ?: now.list.lastOrNull { cell -> cell.items.any { !isBlock(it) } }
                ?: now.list.firstOrNull { it.items.isEmpty() }
                ?: now.list.last()
            now = now.put(token, cell.id, cell.items.size)
        }
        return now
    }

    fun encode(): String = list.joinToString("\n") { c ->
        val s = c.style
        val style = listOf(s.align.name, s.down, s.side ?: "", s.icon ?: "", s.space ?: "", s.columns ?: "", if (s.fill) 1 else 0, s.look?.let(SectionBackground::encodeOne) ?: "")
        (listOf(c.id, c.left, c.top, c.right, c.bottom).joinToString(",") + "|" + style.joinToString(",") + "|" + c.items.joinToString(",") { URLEncoder.encode(it, "UTF-8") })
    }

    companion object {
        const val FULL = 10_000
        private const val COLUMNS = 25
        private const val ROWS = 50
        const val STACK = "stack:"
        const val CLOCK = "clock"
        const val NOW_PLAYING = "nowplaying"
        const val WIDGET = "widget:"
        const val RECENTS = "recents"

        /** Everything but apps and groups, which take turns in lines; these take a line each. */
        fun isBlock(token: String) = token == CLOCK || token == NOW_PLAYING || fills(token)
        /** What takes all the height there is in its cell. */
        fun fills(token: String) = token == RECENTS || isWidget(token)
        fun isWidget(token: String) = token.startsWith(WIDGET) || token.startsWith(STACK)

        /** The ids of the widgets that are swiped between in one place, or of the one there is. */
        fun widgetIds(token: String): List<Int> = when {
            token.startsWith(STACK) -> token.removePrefix(STACK).split(',').mapNotNull { it.toIntOrNull() }
            token.startsWith(WIDGET) -> listOfNotNull(token.removePrefix(WIDGET).toIntOrNull())
            else -> emptyList()
        }

        private fun widgetsIn(token: String) = if (token.startsWith(STACK)) widgetIds(token).map { "$WIDGET$it" } else listOf(token)

        /** Where [height] from [top] is between [from] and [to], as [CellStyle.down]. */
        fun downFor(top: Float, height: Float, from: Float, to: Float): Int =
            if (to - from - height < 1f) 500 else ((top - from) / (to - from - height) * 1000).roundToInt().coerceIn(0, 1000)

        /** Null for anything that does not cover the screen exactly once. */
        fun decode(text: String?): Cells? = runCatching {
            val list = text.orEmpty().lines().filter { it.isNotBlank() }.map { line ->
                val (box, style, items) = line.split('|')
                val (id, l, t, r) = box.split(',').map { it.toInt() }
                val b = box.substringAfterLast(',').toInt()
                val s = style.split(',')
                Cell(
                    id, l, t, r, b,
                    items.split(',').filter { it.isNotEmpty() }.map { URLDecoder.decode(it, "UTF-8") },
                    CellStyle(
                        CellAlign.valueOf(s[0]), s[1].toInt().coerceIn(0, 1000), s[2].toIntOrNull(), s[3].toIntOrNull(), s[4].toIntOrNull(),
                        s[5].toIntOrNull()?.coerceIn(1, 6), s[6] == "1", SectionBackground.decodeOne(s[7]),
                    ),
                )
            }
            Cells(list).takeIf { it.covers() }
        }.getOrNull()
    }

    private fun covers(): Boolean = list.isNotEmpty() && list.map { it.id }.toSet().size == list.size &&
        list.all { it.width > 0 && it.height > 0 && it.left >= 0 && it.top >= 0 && it.right <= FULL && it.bottom <= FULL } &&
        list.sumOf { it.width.toLong() * it.height } == FULL.toLong() * FULL &&
        list.indices.none { i -> (i + 1 until list.size).any { j ->
            val a = list[i]; val b = list[j]
            a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom
        } }
}

/** A block of the old home screen, in ten-thousandths of the area the cells will cover. */
class OldBlock(val items: List<String>, val top: Float, val bottom: Float, val style: CellStyle, val widget: Boolean)

/** The old home screen as cells that look the same: one under another, everything standing where it was. */
fun cellsFrom(blocks: List<OldBlock>): Cells {
    val full = Cells.FULL.toFloat()
    val sorted = blocks.sortedBy { it.top }
    if (sorted.isEmpty()) return Cells(listOf(Cell(1, 0, 0, Cells.FULL, Cells.FULL)))
    var from = 0
    val cells = sorted.mapIndexed { i, block ->
        val next = sorted.getOrNull(i + 1)
        val left = sorted.size - i - 1
        // A widget fills its cell, so the line goes along its edge; between others it goes half way.
        val line = when {
            next == null -> full
            block.widget && !next.widget -> block.bottom
            next.widget && !block.widget -> next.top
            else -> (block.bottom + next.top) / 2
        }
        val to = if (next == null) Cells.FULL else line.toInt().coerceIn(from + 100, Cells.FULL - left * 100)
        val down = Cells.downFor(block.top, block.bottom - block.top, from.toFloat(), to.toFloat())
        Cell(i + 1, 0, from, Cells.FULL, to, block.items, block.style.copy(down = down)).also { from = to }
    }
    // Room over or under a widget at an end is a cell of its own, or the widget would grow into it.
    val out = cells.toMutableList()
    sorted.last().takeIf { it.widget && it.bottom < full - 300 && it.bottom > cells.last().top + 100 }?.let {
        val at = it.bottom.toInt()
        out[out.lastIndex] = cells.last().copy(bottom = at)
        out += Cell(cells.size + 1, 0, at, Cells.FULL, Cells.FULL)
    }
    sorted.first().takeIf { it.widget && it.top > 300 && it.top < out.first().bottom - 100 }?.let {
        val at = it.top.toInt()
        out[0] = out[0].copy(top = at)
        out.add(0, Cell(out.size + 1, 0, 0, Cells.FULL, at))
    }
    return Cells(out)
}
