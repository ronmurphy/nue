// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.glass

/** The parts of the home screen that can have a background of their own. */
enum class HomeSection { CLOCK, WIDGETS, NOW_PLAYING, APPS, RECENTS }

/** What is drawn behind a section. Opacity and blur are percentages the style starts at. */
enum class PanelStyle(val opacity: Int, val blur: Int) {
    NONE(0, 0),
    /** One color, as see-through as asked. */
    SOLID(60, 0),
    /** No edge: the color fades out, over a slightly softened wallpaper. */
    SOFT(78, 18),
    /** Strong blur, a shine across the top and a bright rim. */
    AERO(35, 60),
    /** Clear glass that bends the wallpaper at its edges. */
    LIQUID(26, 12);

    /** Blurring or bending the wallpaper takes the picture itself, which nue has to be given. */
    val usesPicture: Boolean get() = blur > 0
}

data class SectionBackground(
    val style: PanelStyle = PanelStyle.NONE,
    val opacity: Int = style.opacity,
    val blur: Int = style.blur,
    val cornersDp: Int = 24,
    /** Null takes a tint from the wallpaper, light or dark to suit the text. */
    val color: Int? = null,
) {
    /** Another style starts from its own opacity and blur; the corners and color are kept. */
    fun restyled(to: PanelStyle) = copy(style = to, opacity = to.opacity, blur = to.blur)

    companion object {
        const val MAX_CORNERS = 48
        private const val AUTO = "auto"

        fun encode(all: Map<HomeSection, SectionBackground>): String =
            all.filterValues { it.style != PanelStyle.NONE }.entries.sortedBy { it.key }.joinToString(";") { (section, b) ->
                "${section.name}:${encodeOne(b)}"
            }

        fun encodeOne(b: SectionBackground): String =
            listOf(b.style.name, b.opacity, b.blur, b.cornersDp, b.color ?: AUTO).joinToString(":")

        /** Anything unreadable is left out, so one bad entry does not cost the others. */
        fun decode(text: String?): Map<HomeSection, SectionBackground> = text.orEmpty().split(';').mapNotNull { entry ->
            val section = HomeSection.entries.firstOrNull { it.name == entry.substringBefore(':') } ?: return@mapNotNull null
            decodeOne(entry.substringAfter(':', ""))?.let { section to it }
        }.toMap()

        fun decodeOne(text: String?): SectionBackground? {
            val parts = text.orEmpty().split(':')
            if (parts.size != 5) return null
            return SectionBackground(
                PanelStyle.entries.firstOrNull { it.name == parts[0] } ?: return null,
                parts[1].toIntOrNull()?.coerceIn(0, 100) ?: return null,
                parts[2].toIntOrNull()?.coerceIn(0, 100) ?: return null,
                parts[3].toIntOrNull()?.coerceIn(0, MAX_CORNERS) ?: return null,
                if (parts[4] == AUTO) null else parts[4].toIntOrNull() ?: return null,
            )
        }
    }
}
