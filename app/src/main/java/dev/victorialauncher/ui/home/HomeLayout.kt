// SPDX-License-Identifier: GPL-3.0-or-later
package dev.victorialauncher.ui.home

/**
 * Where the home screen's rows that are not favorites sit among them (#208): the widget slot,
 * Now Playing, and any widget given a place of its own.
 *
 * Each is a token and a position, the position being how many favorites come before it. Kept
 * as a list rather than a map, because two of them can share a position and the list is what
 * says which comes first. The favorites keep their own order wherever these go, so nothing
 * here can lose one.
 */
object HomeLayout {
    const val WIDGETS = "widgets"
    const val NOW_PLAYING = "nowplaying"
    /** nue's own clock. */
    const val CLOCK = "clock"
    private const val LONE_PREFIX = "widget:"

    fun lone(widgetId: Int) = "$LONE_PREFIX$widgetId"

    fun loneId(token: String): Int? =
        if (token.startsWith(LONE_PREFIX)) token.removePrefix(LONE_PREFIX).toIntOrNull() else null

    const val GROUP_PREFIX = "group:"

    /** A group standing apart from the apps, in an area of its own. */
    fun group(id: String) = "$GROUP_PREFIX$id"

    /** The groups that have a place of their own, in the layout's order. */
    fun groupIds(layout: List<Pair<String, Int>>): List<String> =
        layout.mapNotNull { (token, _) -> token.takeIf { it.startsWith(GROUP_PREFIX) }?.removePrefix(GROUP_PREFIX) }

    /**
     * What a home screen looked like before any of this could move: Now Playing right under
     * the widget slot, or at the top when there is no widget to sit under.
     */
    fun default(widgetPosition: Int, hasWidget: Boolean): List<Pair<String, Int>> =
        listOf(WIDGETS to widgetPosition, NOW_PLAYING to if (hasWidget) widgetPosition else 0)

    /** Null for nothing stored; the widget slot and Now Playing are always in what comes back. */
    fun parse(raw: String?, widgetPosition: Int, hasWidget: Boolean): List<Pair<String, Int>> {
        val stored = raw?.lineSequence()?.mapNotNull { line ->
            val tab = line.lastIndexOf('\t')
            if (tab <= 0) return@mapNotNull null
            val pos = line.substring(tab + 1).toIntOrNull() ?: return@mapNotNull null
            line.substring(0, tab) to pos.coerceAtLeast(0)
        }?.distinctBy { it.first }?.toList()
        if (stored.isNullOrEmpty()) return default(widgetPosition, hasWidget)
        val missing = default(widgetPosition, hasWidget).filter { (token, _) -> stored.none { it.first == token } }
        return stored + missing
    }

    /** The clock starts at the very top, until it is dragged somewhere else. */
    fun withClock(layout: List<Pair<String, Int>>): List<Pair<String, Int>> =
        if (layout.any { it.first == CLOCK }) layout else listOf(CLOCK to 0) + layout

    fun encode(layout: List<Pair<String, Int>>): String =
        layout.joinToString("\n") { (token, pos) -> "$token\t$pos" }

    /**
     * The rows in order: before favorite i, every token placed at i, in the layout's order;
     * past the last favorite, whatever is placed there or beyond. [special] says what to draw
     * for a token, or null to leave it out (a widget since removed, Now Playing switched off).
     */
    fun <R> interleave(
        favorites: List<R>,
        layout: List<Pair<String, Int>>,
        special: (String) -> R?,
    ): List<R> {
        val out = ArrayList<R>(favorites.size + layout.size)
        for (i in 0..favorites.size) {
            layout.forEach { (token, pos) ->
                val at = pos.coerceAtMost(favorites.size)
                if (at == i) special(token)?.let(out::add)
            }
            if (i < favorites.size) out += favorites[i]
        }
        return out
    }

    /**
     * The layout read back off a reordered list. Tokens not on screen to be moved keep where
     * they were, after the ones that were.
     */
    fun <R> fromOrder(
        order: List<R>,
        tokenOf: (R) -> String?,
        previous: List<Pair<String, Int>>,
    ): List<Pair<String, Int>> {
        var favoritesSoFar = 0
        val placed = ArrayList<Pair<String, Int>>()
        order.forEach { item ->
            val token = tokenOf(item)
            if (token == null) favoritesSoFar++ else placed += token to favoritesSoFar
        }
        val shown = placed.map { it.first }.toSet()
        return placed + previous.filter { it.first !in shown }
    }

    /** Gives [widgetId] its own place, just after the widget slot it came out of. */
    fun detach(layout: List<Pair<String, Int>>, widgetId: Int): List<Pair<String, Int>> {
        val token = lone(widgetId)
        if (layout.any { it.first == token }) return layout
        val slot = layout.indexOfFirst { it.first == WIDGETS }
        if (slot < 0) return layout + (token to 0)
        return layout.toMutableList().apply { add(slot + 1, token to layout[slot].second) }
    }

    fun attach(layout: List<Pair<String, Int>>, widgetId: Int): List<Pair<String, Int>> =
        layout.filterNot { it.first == lone(widgetId) }

    /** A position past any number of favorites: under them all, and still there as more are added. */
    const val BOTTOM = 10_000

    fun toBottom(layout: List<Pair<String, Int>>, widgetId: Int): List<Pair<String, Int>> =
        attach(layout, widgetId) + (lone(widgetId) to BOTTOM)

    /** Rows dropped after the last of [favorites] apps stay at the bottom rather than at a count. */
    fun pinBottom(layout: List<Pair<String, Int>>, favorites: Int): List<Pair<String, Int>> =
        if (favorites == 0) layout else layout.map { (token, pos) -> token to if (pos >= favorites) BOTTOM else pos }

    /** The widgets that have a place of their own, in the layout's order. */
    fun loneIds(layout: List<Pair<String, Int>>): List<Int> = layout.mapNotNull { loneId(it.first) }
}
