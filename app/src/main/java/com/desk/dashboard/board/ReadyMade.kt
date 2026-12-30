package com.desk.dashboard.board

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A preset that comes with the app: a whole dashboard for one purpose, in landscape (12 × 6) and
 * portrait (5 × 10). Adding one makes an ordinary preset, the user's to change; nothing they
 * already have is touched.
 */
class ReadyMade(val name: String, val description: String, val landscape: GridLayout, val portrait: GridLayout) {
    /** A new preset from this, with tiles of its own (so its timers and lists aren't shared). */
    fun toPreset(newId: () -> String): Preset {
        val ids = HashMap<String, String>()
        fun own(l: GridLayout) = l.copy(tiles = l.tiles.map { it.copy(id = ids.getOrPut(it.id, newId)) })
        val both = listOf(own(landscape), own(portrait))
        return Preset(newId(), name, both.associateBy { it.key }, landscape.key)
    }

    companion object {
        private const val ACCENT = "ACCENT"
        private const val ALT = "ALT"

        /** [name] ties a tile's landscape and portrait places together. */
        private class Tile(val name: String, val type: String, val style: String, val cfg: JsonObject, val wide: IntArray?, val tall: IntArray?)

        private fun tile(type: String, wide: IntArray?, tall: IntArray?, style: String = "PLAIN", name: String = type, vararg cfg: Pair<String, Any>) =
            Tile(name, type, style, JsonObject(cfg.associate { (k, v) ->
                k to when (v) {
                    is Boolean -> JsonPrimitive(v)
                    is Number -> JsonPrimitive(v)
                    is List<*> -> JsonArray(v.map { JsonPrimitive(it.toString()) })
                    else -> JsonPrimitive(v.toString())
                }
            }), wide, tall)

        private fun at(x: Int, y: Int, w: Int, h: Int) = intArrayOf(x, y, w, h)

        private fun of(name: String, description: String, vararg tiles: Tile): ReadyMade {
            fun layout(cols: Int, rows: Int, place: (Tile) -> IntArray?) = GridLayout(cols, rows, tiles.mapNotNull { t ->
                place(t)?.let { (x, y, w, h) -> TileSpec(t.name, t.type, x, y, w, h, t.style, t.cfg) }
            })
            return ReadyMade(name, description, layout(12, 6) { it.wide }, layout(5, 10) { it.tall })
        }

        val all = listOf(
            of(
                "Study desk", "Focus sessions, your to-do list, and the days left until exams and deadlines.",
                tile("clock", at(0, 0, 5, 2), at(0, 0, 5, 2), ACCENT),
                tile("timer", at(5, 0, 4, 2), at(0, 2, 3, 2), cfg = arrayOf("mode" to "focus")),
                tile("ambient", at(9, 0, 3, 2), at(3, 2, 2, 2), ALT),
                tile("checklist", at(0, 2, 4, 4), at(0, 6, 3, 4), cfg = arrayOf("title" to "To do")),
                tile("agenda", at(4, 2, 5, 2), at(0, 4, 5, 2)),
                tile("countdown", at(4, 4, 4, 2), at(3, 6, 2, 2)),
                tile("weather", at(9, 2, 3, 2), at(3, 8, 2, 2)),
                tile("music", at(8, 4, 4, 2), null),
            ),
            of(
                "Work", "Your day as one line, the next few days, other time zones and quick notes.",
                tile("clock", at(0, 0, 4, 2), at(0, 0, 5, 2), ACCENT),
                tile("worldclock", at(4, 0, 4, 2), at(0, 8, 3, 2), cfg = arrayOf("zones" to listOf("Europe/London", "America/New_York", "Asia/Tokyo"))),
                tile("weather", at(8, 0, 4, 2), at(3, 8, 2, 2)),
                tile("dayline", at(0, 2, 12, 1), at(0, 2, 5, 1)),
                tile("agenda", at(0, 3, 5, 3), at(0, 3, 5, 2), cfg = arrayOf("days" to 3)),
                tile("checklist", at(5, 3, 4, 3), at(0, 5, 3, 3), cfg = arrayOf("title" to "Today's tasks")),
                tile("note", at(9, 3, 3, 2), at(3, 5, 2, 2), ALT),
                tile("timer", at(9, 5, 3, 1), at(3, 7, 2, 1), cfg = arrayOf("mode" to "focus")),
            ),
            of(
                "Bedside", "A very large clock, tomorrow's alarm and weather, and rain to fall asleep to.",
                tile("clock", at(0, 0, 8, 4), at(0, 0, 5, 3), ACCENT),
                tile("alarm", at(8, 0, 4, 2), at(0, 3, 5, 2)),
                tile("weather", at(8, 2, 4, 2), at(0, 5, 3, 2)),
                tile("ambient", at(0, 4, 4, 2), at(3, 5, 2, 2), ALT),
                tile("agenda", at(4, 4, 5, 2), at(0, 7, 5, 2)),
                tile("controls", at(9, 4, 3, 2), at(0, 9, 5, 1)),
            ),
            of(
                "Kitchen", "Two timers, a shopping list, the family's plans and your photos.",
                tile("clock", at(0, 0, 4, 2), at(0, 0, 5, 2), ACCENT),
                tile("timer", at(4, 0, 4, 2), at(0, 2, 3, 2), name = "timer1", cfg = arrayOf("title" to "Timer 1")),
                tile("timer", at(8, 0, 4, 2), at(3, 2, 2, 2), name = "timer2", cfg = arrayOf("title" to "Timer 2")),
                tile("checklist", at(0, 2, 4, 4), at(0, 4, 3, 4), cfg = arrayOf("title" to "Shopping")),
                tile("agenda", at(4, 2, 5, 2), at(0, 8, 5, 2)),
                tile("photos", at(4, 4, 4, 2), at(3, 6, 2, 2)),
                tile("weather", at(9, 2, 3, 2), at(3, 4, 2, 2)),
                tile("music", at(8, 4, 4, 2), null),
            ),
            of(
                "Music", "What's playing, large, with volume within reach.",
                tile("music", at(0, 0, 7, 5), at(0, 0, 5, 5)),
                tile("controls", at(0, 5, 7, 1), at(0, 5, 5, 1)),
                tile("clock", at(7, 0, 5, 2), at(0, 6, 5, 2), ACCENT),
                tile("weather", at(7, 2, 5, 2), at(0, 8, 3, 2)),
                tile("ambient", at(7, 4, 2, 2), at(3, 8, 2, 2), ALT),
                tile("agenda", at(9, 4, 3, 2), null),
            ),
        )
    }
}
