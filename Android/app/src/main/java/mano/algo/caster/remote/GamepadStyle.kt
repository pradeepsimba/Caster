package mano.algo.caster.remote

/**
 * What the buttons are called: the same controls and button bits, only the names and symbols on them change. The PC app
 * has the same list for its key page (`GamepadPage.java`); the bits sent never depend on the style.
 */
enum class GamepadStyle(val id: String, val title: String) {
    GENERIC("generic", "Generic"),
    XBOX("xbox", "Xbox"),
    PLAYSTATION("playstation", "PlayStation 5"),
    NINTENDO("nintendo", "Nintendo"),
    ;

    /** The text on the control. */
    fun label(c: GamepadControl): String = names(c)?.first ?: c.label

    /** The name read out for accessibility and shown in the "Add a control" list. */
    fun title(c: GamepadControl): String = names(c)?.second ?: c.title

    private fun names(c: GamepadControl): Pair<String, String>? = when (this) {
        GENERIC -> null
        XBOX -> when (c) {
            GamepadControl.TRIANGLE -> "Y" to "Y (top)"
            GamepadControl.CROSS -> "A" to "A (bottom)"
            GamepadControl.SQUARE -> "X" to "X (left)"
            GamepadControl.CIRCLE -> "B" to "B (right)"
            GamepadControl.L1 -> "LB" to "LB"
            GamepadControl.L2 -> "LT" to "LT"
            GamepadControl.R1 -> "RB" to "RB"
            GamepadControl.R2 -> "RT" to "RT"
            GamepadControl.SELECT -> "View" to "View"
            GamepadControl.START -> "Menu" to "Menu"
            GamepadControl.L3 -> "LS" to "LS (press left stick)"
            GamepadControl.R3 -> "RS" to "RS (press right stick)"
            else -> null
        }
        PLAYSTATION -> when (c) {
            GamepadControl.SELECT -> "Create" to "Create"
            GamepadControl.START -> "Options" to "Options"
            else -> null // △ ✕ □ ○ L1 L2 R1 R2 L3 R3 are the generic names already
        }
        NINTENDO -> when (c) {
            GamepadControl.TRIANGLE -> "X" to "X (top)"
            GamepadControl.CROSS -> "B" to "B (bottom)"
            GamepadControl.SQUARE -> "Y" to "Y (left)"
            GamepadControl.CIRCLE -> "A" to "A (right)"
            GamepadControl.L1 -> "L" to "L"
            GamepadControl.L2 -> "ZL" to "ZL"
            GamepadControl.R1 -> "R" to "R"
            GamepadControl.R2 -> "ZR" to "ZR"
            GamepadControl.SELECT -> "−" to "Minus"
            GamepadControl.START -> "+" to "Plus"
            GamepadControl.L3 -> "LS" to "LS (press left stick)"
            GamepadControl.R3 -> "RS" to "RS (press right stick)"
            else -> null
        }
    }

    companion object {
        fun fromId(id: String?): GamepadStyle = entries.firstOrNull { it.id == id } ?: GENERIC
    }
}
