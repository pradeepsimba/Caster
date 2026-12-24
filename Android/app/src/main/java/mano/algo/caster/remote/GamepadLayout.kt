package mano.algo.caster.remote

import org.json.JSONArray
import org.json.JSONObject

/** The things that can be put on a game controller layout. [bit] is the button bit of [GamepadState]; sticks have none. */
enum class GamepadControl(
    val title: String,
    val label: String,
    val bit: Int,
    val stick: Boolean = false,
    val wide: Boolean = false,
    val right: Boolean = false,
) {
    UP("Up", "▲", GamepadState.UP),
    DOWN("Down", "▼", GamepadState.DOWN),
    LEFT("Left", "◀", GamepadState.LEFT),
    RIGHT("Right", "▶", GamepadState.RIGHT),
    TRIANGLE("Triangle", "△", GamepadState.TRIANGLE),
    CROSS("Cross", "✕", GamepadState.CROSS),
    SQUARE("Square", "□", GamepadState.SQUARE),
    CIRCLE("Circle", "○", GamepadState.CIRCLE),
    L1("L1", "L1", GamepadState.L1, wide = true),
    L2("L2", "L2", GamepadState.L2, wide = true),
    R1("R1", "R1", GamepadState.R1, wide = true),
    R2("R2", "R2", GamepadState.R2, wide = true),
    SELECT("Select", "Select", GamepadState.SELECT, wide = true),
    START("Start", "Start", GamepadState.START, wide = true),
    L3("L3 (press left stick)", "L3", GamepadState.L3),
    R3("R3 (press right stick)", "R3", GamepadState.R3),
    LEFT_STICK("Left stick", "", 0, stick = true),
    RIGHT_STICK("Right stick (mouse)", "", 0, stick = true, right = true),
    ;

    /** Size a newly added control starts with (see [LayoutItem.size]). */
    val defaultSize: Float get() = if (stick) 0.36f else 0.145f
}

/**
 * One control on a layout. [x] and [y] are the centre as fractions of the screen's width and height, and [size] is a
 * fraction of the screen's shorter side, so a layout looks the same on every phone.
 */
data class LayoutItem(val id: Long, val control: GamepadControl, val x: Float, val y: Float, val size: Float)

/** A named arrangement of controls, one per game. Every change returns a new layout. */
data class GamepadLayout(val name: String, val items: List<LayoutItem> = emptyList()) {

    fun add(control: GamepadControl, x: Float = 0.5f, y: Float = 0.5f): GamepadLayout {
        val id = (items.maxOfOrNull { it.id } ?: 0L) + 1L
        val size = control.defaultSize
        return copy(items = items + LayoutItem(id, control, x.coerceIn(0f, 1f), y.coerceIn(0f, 1f), size))
    }

    /** Moves a control by a fraction of the screen; the centre stays on the screen. */
    fun move(id: Long, dx: Float, dy: Float): GamepadLayout = change(id) {
        it.copy(x = (it.x + dx).coerceIn(0f, 1f), y = (it.y + dy).coerceIn(0f, 1f))
    }

    fun resize(id: Long, delta: Float): GamepadLayout = change(id) {
        it.copy(size = (it.size + delta).coerceIn(MIN_SIZE, MAX_SIZE))
    }

    fun remove(id: Long): GamepadLayout = copy(items = items.filterNot { it.id == id })

    private fun change(id: Long, f: (LayoutItem) -> LayoutItem) = copy(items = items.map { if (it.id == id) f(it) else it })

    fun toJson(): JSONObject = JSONObject().put("name", name).put(
        "items",
        JSONArray().also { array ->
            items.forEach {
                array.put(
                    JSONObject().put("id", it.id).put("c", it.control.name)
                        .put("x", it.x.toDouble()).put("y", it.y.toDouble()).put("s", it.size.toDouble()),
                )
            }
        },
    )

    companion object {
        const val MIN_SIZE = 0.08f
        const val MAX_SIZE = 0.55f
        const val MAX_ITEMS = 40
        const val MAX_NAME = 40
        const val DEFAULT_NAME = "Default"

        /** The layout every phone starts with: D-pad and left stick on the left, face buttons and right stick on the right. */
        fun builtIn(): GamepadLayout {
            val b = GamepadControl.UP.defaultSize
            var id = 0L
            fun item(c: GamepadControl, x: Float, y: Float) = LayoutItem(++id, c, x, y, c.defaultSize)
            return GamepadLayout(
                DEFAULT_NAME,
                listOf(
                    item(GamepadControl.L2, 0.07f, 0.12f), item(GamepadControl.L1, 0.19f, 0.12f),
                    item(GamepadControl.R1, 0.81f, 0.12f), item(GamepadControl.R2, 0.93f, 0.12f),
                    item(GamepadControl.UP, 0.09f, 0.45f - b), item(GamepadControl.LEFT, 0.036f, 0.45f),
                    item(GamepadControl.RIGHT, 0.144f, 0.45f), item(GamepadControl.DOWN, 0.09f, 0.45f + b),
                    item(GamepadControl.TRIANGLE, 0.91f, 0.45f - b), item(GamepadControl.SQUARE, 0.856f, 0.45f),
                    item(GamepadControl.CIRCLE, 0.964f, 0.45f), item(GamepadControl.CROSS, 0.91f, 0.45f + b),
                    item(GamepadControl.LEFT_STICK, 0.24f, 0.79f), item(GamepadControl.RIGHT_STICK, 0.76f, 0.79f),
                    item(GamepadControl.SELECT, 0.44f, 0.93f), item(GamepadControl.START, 0.56f, 0.93f),
                    item(GamepadControl.L3, 0.40f, 0.78f), item(GamepadControl.R3, 0.60f, 0.78f),
                ),
            )
        }

        /** A usable name: trimmed, one line, at most [MAX_NAME] characters; blank gives null. */
        fun cleanName(raw: String): String? =
            raw.replace(Regex("[\\p{Cntrl}]"), " ").trim().take(MAX_NAME).trim().takeIf { it.isNotEmpty() }

        /** [wanted] if it is free among [taken] (ignoring case), otherwise "name 2", "name 3", ... */
        fun uniqueName(wanted: String, taken: Collection<String>): String {
            val used = taken.map { it.lowercase() }.toSet()
            if (wanted.lowercase() !in used) return wanted
            var n = 2
            while ("$wanted $n".lowercase() in used) n++
            return "$wanted $n"
        }

        fun fromJson(o: JSONObject): GamepadLayout? {
            val name = cleanName(o.optString("name")) ?: return null
            val array = o.optJSONArray("items") ?: JSONArray()
            val items = ArrayList<LayoutItem>()
            for (i in 0 until minOf(array.length(), MAX_ITEMS)) {
                val e = array.optJSONObject(i) ?: continue
                val control = runCatching { GamepadControl.valueOf(e.optString("c")) }.getOrNull() ?: continue
                val x = e.optDouble("x", Double.NaN)
                val y = e.optDouble("y", Double.NaN)
                val s = e.optDouble("s", Double.NaN)
                if (x.isNaN() || y.isNaN() || s.isNaN()) continue
                items += LayoutItem(
                    e.optLong("id", (i + 1).toLong()),
                    control,
                    x.toFloat().coerceIn(0f, 1f),
                    y.toFloat().coerceIn(0f, 1f),
                    s.toFloat().coerceIn(MIN_SIZE, MAX_SIZE),
                )
            }
            return GamepadLayout(name, items.distinctBy { it.id })
        }
    }
}

/** What is saved on the phone: the layouts the owner made and which one is in use. The built-in one is never saved. */
data class GamepadLayoutBook(val layouts: List<GamepadLayout> = emptyList(), val active: String = GamepadLayout.DEFAULT_NAME) {

    /** Every layout that can be chosen, the built-in one first. */
    fun all(): List<GamepadLayout> = listOf(GamepadLayout.builtIn()) + layouts

    /** The layout in use (the built-in one if the chosen one is gone). */
    fun current(): GamepadLayout = all().firstOrNull { it.name == active } ?: GamepadLayout.builtIn()

    fun isBuiltIn(name: String) = name == GamepadLayout.DEFAULT_NAME

    /** Adds or replaces a layout (never the built-in one). */
    fun with(layout: GamepadLayout): GamepadLayoutBook {
        if (isBuiltIn(layout.name)) return this
        val exists = layouts.any { it.name == layout.name }
        return copy(layouts = if (exists) layouts.map { if (it.name == layout.name) layout else it } else layouts + layout)
    }

    /** A new layout called [wanted] (made unique), empty or a copy of [from]; it becomes the one in use. */
    fun create(wanted: String, from: GamepadLayout? = null): GamepadLayoutBook {
        val name = GamepadLayout.cleanName(wanted) ?: return this
        val unique = GamepadLayout.uniqueName(name, all().map { it.name })
        val made = GamepadLayout(unique, from?.items ?: emptyList())
        return copy(layouts = layouts + made, active = unique)
    }

    fun delete(name: String): GamepadLayoutBook {
        if (isBuiltIn(name)) return this
        return copy(layouts = layouts.filterNot { it.name == name }, active = if (active == name) GamepadLayout.DEFAULT_NAME else active)
    }

    fun use(name: String): GamepadLayoutBook = if (all().any { it.name == name }) copy(active = name) else this

    fun toJson(): String = JSONObject().put("active", active).put("layouts", JSONArray().also { a -> layouts.forEach { a.put(it.toJson()) } }).toString()

    companion object {
        const val MAX_LAYOUTS = 50

        /** Reads what [toJson] wrote; anything unreadable gives an empty book rather than an error. */
        fun fromJson(text: String?): GamepadLayoutBook {
            if (text.isNullOrBlank()) return GamepadLayoutBook()
            return runCatching {
                val o = JSONObject(text)
                val array = o.optJSONArray("layouts") ?: JSONArray()
                val read = ArrayList<GamepadLayout>()
                for (i in 0 until minOf(array.length(), MAX_LAYOUTS)) {
                    val layout = array.optJSONObject(i)?.let { GamepadLayout.fromJson(it) } ?: continue
                    if (layout.name != GamepadLayout.DEFAULT_NAME && read.none { it.name.equals(layout.name, true) }) read += layout
                }
                GamepadLayoutBook(read, o.optString("active", GamepadLayout.DEFAULT_NAME))
            }.getOrDefault(GamepadLayoutBook())
        }
    }
}
