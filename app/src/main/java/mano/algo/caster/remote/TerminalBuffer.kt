package mano.algo.caster.remote

/**
 * Pure-Kotlin VT100/ANSI terminal screen buffer with scrollback and basic SGR color tracking.
 */
class TerminalBuffer(
    val cols: Int = 80,
    val rows: Int = 24,
    private val maxScrollback: Int = 600,
) {
    data class Cell(
        val ch: Char = ' ',
        val fgIndex: Int = DEFAULT_FG,
        val bold: Boolean = false,
    )

    data class Line(val cells: List<Cell>) {
        fun asString(): String = buildString(cells.size) {
            for (c in cells) append(c.ch)
        }.trimEnd()
    }

    data class Snapshot(
        val lines: List<Line>,
        val cursorRow: Int,
        val cursorCol: Int,
        val applicationCursorKeys: Boolean = false,
    )

    private val scrollback = ArrayDeque<Line>()
    private var screen = Array(rows) { Array(cols) { Cell() } }
    private var cursorRow = 0
    private var cursorCol = 0
    private var currentFg = DEFAULT_FG
    private var currentBold = false
    private var applicationCursorKeys = false

    private enum class ParseState { NORMAL, ESC, CSI, OSC }
    private var parseState = ParseState.NORMAL
    private val csiParams = StringBuilder()

    @Synchronized
    fun append(text: String) {
        for (ch in text) {
            processChar(ch)
        }
    }

    @Synchronized
    fun clearAll() {
        scrollback.clear()
        for (r in 0 until rows) {
            for (c in 0 until cols) screen[r][c] = Cell()
        }
        cursorRow = 0
        cursorCol = 0
        currentFg = DEFAULT_FG
        currentBold = false
        applicationCursorKeys = false
        parseState = ParseState.NORMAL
        csiParams.clear()
    }

    @Synchronized
    fun snapshot(): Snapshot {
        val all = ArrayList<Line>(scrollback.size + rows)
        all.addAll(scrollback)
        for (r in 0 until rows) {
            all.add(Line(screen[r].toList()))
        }
        // Trim trailing blank lines below the cursor for cleaner mobile scrolling.
        val minKeep = scrollback.size + cursorRow + 1
        while (all.size > minKeep && all.last().asString().isEmpty()) {
            all.removeAt(all.lastIndex)
        }
        return Snapshot(
            lines = all,
            cursorRow = scrollback.size + cursorRow,
            cursorCol = cursorCol,
            applicationCursorKeys = applicationCursorKeys,
        )
    }

    private fun processChar(ch: Char) {
        when (parseState) {
            ParseState.ESC -> {
                when (ch) {
                    '[' -> {
                        csiParams.clear()
                        parseState = ParseState.CSI
                    }
                    ']' -> parseState = ParseState.OSC
                    'M' -> {
                        if (cursorRow > 0) cursorRow--
                        parseState = ParseState.NORMAL
                    }
                    else -> parseState = ParseState.NORMAL
                }
                return
            }
            ParseState.OSC -> {
                if (ch == '\u0007' || ch == '\u009C') {
                    parseState = ParseState.NORMAL
                }
                return
            }
            ParseState.CSI -> {
                if (ch in '\u0020'..'\u003F') {
                    csiParams.append(ch)
                } else {
                    handleCsi(ch, csiParams.toString())
                    parseState = ParseState.NORMAL
                }
                return
            }
            ParseState.NORMAL -> Unit
        }

        when (ch) {
            '\u001B' -> parseState = ParseState.ESC
            '\r' -> cursorCol = 0
            '\n' -> lineFeed()
            '\b' -> if (cursorCol > 0) cursorCol--
            '\t' -> {
                val next = ((cursorCol / 8) + 1) * 8
                cursorCol = next.coerceAtMost(cols - 1)
            }
            '\u0007' -> Unit
            else -> if (ch >= ' ') {
                if (cursorCol >= cols) {
                    cursorCol = 0
                    lineFeed()
                }
                screen[cursorRow][cursorCol] = Cell(ch, currentFg, currentBold)
                cursorCol++
            }
        }
    }

    private fun lineFeed() {
        if (cursorRow < rows - 1) {
            cursorRow++
        } else {
            scrollback.addLast(Line(screen[0].toList()))
            while (scrollback.size > maxScrollback) scrollback.removeFirst()
            for (r in 0 until rows - 1) {
                screen[r] = screen[r + 1]
            }
            screen[rows - 1] = Array(cols) { Cell() }
        }
    }

    private fun handleCsi(cmd: Char, rawParams: String) {
        if (rawParams.startsWith(">") || rawParams.startsWith("<") || rawParams.startsWith("=")) return
        val isPrivate = rawParams.startsWith("?")
        val cleaned = rawParams.removePrefix("?")
        val params = if (cleaned.isEmpty()) emptyList() else cleaned.split(';').map { it.toIntOrNull() ?: 0 }
        val p0 = params.getOrElse(0) { 0 }
        val p1 = params.getOrElse(1) { 0 }

        if (isPrivate) {
            when (cmd) {
                'h' -> if (1 in params) applicationCursorKeys = true
                'l' -> if (1 in params) applicationCursorKeys = false
            }
            return
        }

        when (cmd) {
            'A' -> cursorRow = (cursorRow - p0.coerceAtLeast(1)).coerceAtLeast(0)
            'B' -> cursorRow = (cursorRow + p0.coerceAtLeast(1)).coerceAtMost(rows - 1)
            'C' -> cursorCol = (cursorCol + p0.coerceAtLeast(1)).coerceAtMost(cols - 1)
            'D' -> cursorCol = (cursorCol - p0.coerceAtLeast(1)).coerceAtLeast(0)
            'G' -> cursorCol = (p0.coerceAtLeast(1) - 1).coerceIn(0, cols - 1)
            'H', 'f' -> {
                cursorRow = (p0.coerceAtLeast(1) - 1).coerceIn(0, rows - 1)
                cursorCol = (p1.coerceAtLeast(1) - 1).coerceIn(0, cols - 1)
            }
            'J' -> when (p0) {
                0 -> {
                    clearLineRange(cursorRow, cursorCol, cols)
                    for (r in cursorRow + 1 until rows) clearLineRange(r, 0, cols)
                }
                1 -> {
                    for (r in 0 until cursorRow) clearLineRange(r, 0, cols)
                    clearLineRange(cursorRow, 0, (cursorCol + 1).coerceAtMost(cols))
                }
                2, 3 -> {
                    for (r in 0 until rows) clearLineRange(r, 0, cols)
                }
            }
            'K' -> when (p0) {
                0 -> clearLineRange(cursorRow, cursorCol, cols)
                1 -> clearLineRange(cursorRow, 0, (cursorCol + 1).coerceAtMost(cols))
                2 -> clearLineRange(cursorRow, 0, cols)
            }
            'P' -> {
                val count = p0.coerceAtLeast(1)
                val row = screen[cursorRow]
                for (c in cursorCol until cols) {
                    row[c] = if (c + count < cols) row[c + count] else Cell()
                }
            }
            '@' -> {
                val count = p0.coerceAtLeast(1)
                val row = screen[cursorRow]
                for (c in (cols - 1) downTo cursorCol) {
                    row[c] = if (c - count >= cursorCol) row[c - count] else Cell()
                }
            }
            'm' -> handleSgr(if (params.isEmpty()) listOf(0) else params)
        }
    }

    private fun handleSgr(codes: List<Int>) {
        var i = 0
        while (i < codes.size) {
            when (val code = codes[i]) {
                0 -> {
                    currentFg = DEFAULT_FG
                    currentBold = false
                }
                1 -> currentBold = true
                22 -> currentBold = false
                in 30..37 -> currentFg = code - 30
                38, 48 -> {
                    val mode = codes.getOrNull(i + 1)
                    if (mode == 5) i += 2 else if (mode == 2) i += 4
                }
                39 -> currentFg = DEFAULT_FG
                in 90..97 -> currentFg = (code - 90) + 8
            }
            i++
        }
    }

    private fun clearLineRange(row: Int, startCol: Int, endCol: Int) {
        val s = startCol.coerceIn(0, cols)
        val e = endCol.coerceIn(s, cols)
        for (c in s until e) screen[row][c] = Cell()
    }

    companion object {
        const val DEFAULT_FG = -1
    }
}
