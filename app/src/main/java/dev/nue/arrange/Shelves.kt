// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.arrange

/** The three parts of the home screen: under the status bar, floating between, and by the thumb. */
enum class Shelf { TOP, MIDDLE, BOTTOM }

/** Where one row stands: its shelf, and what it moves with. Apps next to each other are one [unit]. */
data class Place(val shelf: Shelf, val unit: String, val first: Boolean, val last: Boolean, val inUnit: Int)

/**
 * Where each shelf begins, kept as two more tokens in the home screen's layout. The room left
 * over goes to those two places, so nobody has to set a gap by number.
 */
object Shelves {
    private const val PREFIX = "shelf:"
    const val MIDDLE = PREFIX + "middle"
    const val BOTTOM = PREFIX + "bottom"
    const val APPS = "apps:"
    private const val END = 10_000

    fun isMark(token: String?) = token == MIDDLE || token == BOTTOM
    fun of(token: String): Shelf? = when (token) { MIDDLE -> Shelf.MIDDLE; BOTTOM -> Shelf.BOTTOM; else -> null }

    fun stored(layout: List<Pair<String, Int>>) = layout.any { it.first == BOTTOM } && layout.any { it.first == MIDDLE }

    /** A layout from before there were shelves looks as it did: the apps low, centered, or after a gap of their own. */
    fun placed(layout: List<Pair<String, Int>>, low: Boolean, centered: Boolean): List<Pair<String, Int>> =
        if (stored(layout)) layout else layout.filterNot { isMark(it.first) } + when {
            low -> listOf(MIDDLE to 0, BOTTOM to 0)
            centered -> listOf(MIDDLE to 0, BOTTOM to END)
            else -> listOf(MIDDLE to END, BOTTOM to END)
        }

    /** [tokenOf] is null for an app or group among the apps. Those [carried] are kept apart from the rest. */
    fun <T> places(items: List<T>, tokenOf: (T) -> String?, carried: (T) -> Boolean = { false }): List<Place> {
        var shelf = Shelf.TOP
        val runs = HashMap<Shelf, Int>()
        val out = ArrayList<Place>(items.size)
        items.forEachIndexed { i, item ->
            val token = tokenOf(item)
            if (token != null) {
                of(token)?.let { shelf = it }
                out += Place(shelf, token, first = true, last = true, inUnit = 0)
                return@forEachIndexed
            }
            val before = items.getOrNull(i - 1)
            val after = items.getOrNull(i + 1)
            val first = before == null || tokenOf(before) != null || carried(before) != carried(item)
            val last = after == null || tokenOf(after) != null || carried(after) != carried(item)
            if (first) runs[shelf] = (runs[shelf] ?: -1) + 1
            val run = runs.getValue(shelf)
            out += Place(shelf, APPS + shelf.name + if (run == 0) "" else ":$run", first, last, if (first) 0 else out.last().inUnit + 1)
        }
        return out
    }

    /** What a lift is kept under. What floats in the middle floats together. */
    fun liftKey(place: Place) = if (place.shelf == Shelf.MIDDLE) MIDDLE else place.unit

    /** How far up something was moved, as room over it and under it, in dp. The middle takes none: see [share]. */
    fun room(shelf: Shelf, lift: Int): Pair<Int, Int> = when (shelf) {
        Shelf.TOP -> maxOf(0, -lift) to 0
        Shelf.MIDDLE -> 0 to 0
        Shelf.BOTTOM -> 0 to maxOf(0, lift)
    }

    /** The part of the room left over that goes before [mark]; the middle moves by sharing it unevenly, from -100 to 100. */
    fun share(mark: Shelf, middle: Int): Float {
        val up = middle.coerceIn(-100, 100) / 100f
        return (if (mark == Shelf.MIDDLE) 1f - up else 1f + up).coerceAtLeast(0.001f)
    }

    /** With [left] dp still free, so that nothing can be moved off the screen. */
    fun liftRange(shelf: Shelf, lift: Int, left: Int): IntRange = when (shelf) {
        Shelf.TOP -> minOf(lift - left, -1)..0
        Shelf.MIDDLE -> -100..100
        Shelf.BOTTOM -> 0..maxOf(lift + left, 1)
    }

    fun encode(lifts: Map<String, Int>) = lifts.entries.sortedBy { it.key }.joinToString(";") { "${it.key}=${it.value}" }

    fun decode(text: String?): Map<String, Int> = text.orEmpty().split(';').mapNotNull { entry ->
        val value = entry.substringAfterLast('=', "").toIntOrNull() ?: return@mapNotNull null
        entry.substringBeforeLast('=').takeIf { it.isNotEmpty() }?.let { it to value }
    }.toMap()
}

/** [order] with the [carried] rows, which are next to each other, taken to where they are held, or null to stay. */
fun <T> carriedTo(order: List<T>, carried: Set<String>, keyOf: (T) -> String, cells: Map<String, DragCell>, held: androidx.compose.ui.geometry.Rect): List<T>? {
    val from = order.indexOfFirst { keyOf(it) in carried }
    if (from < 0) return null
    val moving = order.filter { keyOf(it) in carried }
    val rest = order.filterNot { keyOf(it) in carried }
    val places = rest.map { cells[keyOf(it)] }.toMutableList<DragCell?>()
    val boxes = moving.mapNotNull { cells[keyOf(it)]?.rect }
    if (boxes.size != moving.size) return null
    val box = androidx.compose.ui.geometry.Rect(boxes.minOf { it.left }, boxes.minOf { it.top }, boxes.maxOf { it.right }, boxes.maxOf { it.bottom })
    places.add(from, DragCell(box, wide = moving.size > 1 || cells.getValue(keyOf(moving[0])).wide))
    val to = dragTarget(places, from, held) ?: return null
    return rest.toMutableList().apply { addAll(to, moving) }
}
