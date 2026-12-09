package mano.algo.caster.remote

/**
 * Pure-Kotlin VT100/ANSI terminal screen buffer with scrollback, alternate screen,
 * scroll regions, and SGR color/attribute tracking.
 */
class TerminalBuffer(
    cols: Int = 80,
    rows: Int = 24,
    private val maxScrollback: Int = 600,
) {
    var cols: Int = cols.coerceAtLeast(10)
        private set
    var rows: Int = rows.coerceAtLeast(4)
        private set

    data class Cell(
        val ch: Char = ' ',
        val fgIndex: Int = DEFAULT_FG,
        val bold: Boolean = false,
        val inverse: Boolean = false,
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
    private var screen = Array(this.rows) { Array(this.cols) { Cell() } }
    private var altScreen: Array<Array<Cell>>? = null
    private var inAltScreen = false

    private var cursorRow = 0
    private var cursorCol = 0
    private var savedRow = 0
    private var savedCol = 0
    private var savedFg = DEFAULT_FG
    private var savedBold = false
    private var savedInverse = false

    private var scrollTop = 0
    private var scrollBottom = this.rows - 1

    private var currentFg = DEFAULT_FG
    private var currentBold = false
    private var currentInverse = false
    private var applicationCursorKeys = false

    private enum class ParseState { NORMAL, ESC, ESC_CHARSET, CSI, OSC }
    private var parseState = ParseState.NORMAL
    private var oscEsc = false
    private val csiParams = StringBuilder()

    @Synchronized
    fun append(text: String) {
        for (ch in text) {
            processChar(ch)
        }
    }

    @Synchronized
    fun resize(newCols: Int, newRows: Int) {
        val targetCols = newCols.coerceAtLeast(10)
        val targetRows = newRows.coerceAtLeast(4)
        if (targetCols == cols && targetRows == rows) return

        screen = resizeGrid(screen, targetRows, targetCols)
        altScreen = altScreen?.let { resizeGrid(it, targetRows, targetCols) }
        cols = targetCols
        rows = targetRows
        scrollTop = 0
        scrollBottom = rows - 1
        cursorRow = cursorRow.coerceIn(0, rows - 1)
        cursorCol = cursorCol.coerceIn(0, cols - 1)
        savedRow = savedRow.coerceIn(0, rows - 1)
        savedCol = savedCol.coerceIn(0, cols - 1)
    }

    private fun resizeGrid(
        old: Array<Array<Cell>>,
        newRows: Int,
        newCols: Int,
    ): Array<Array<Cell>> {
        val next = Array(newRows) { Array(newCols) { Cell() } }
        val copyRows = minOf(old.size, newRows)
        for (r in 0 until copyRows) {
            val copyCols = minOf(old[r].size, newCols)
            for (c in 0 until copyCols) {
                next[r][c] = old[r][c]
            }
        }
        return next
    }

    @Synchronized
    fun clearAll() {
        scrollback.clear()
        inAltScreen = false
        altScreen = null
        screen = Array(rows) { Array(cols) { Cell() } }
        cursorRow = 0
        cursorCol = 0
        savedRow = 0
        savedCol = 0
        scrollTop = 0
        scrollBottom = rows - 1
        currentFg = DEFAULT_FG
        currentBold = false
        currentInverse = false
        savedFg = DEFAULT_FG
        savedBold = false
        savedInverse = false
        applicationCursorKeys = false
        parseState = ParseState.NORMAL
        oscEsc = false
        csiParams.clear()
    }

    @Synchronized
    fun snapshot(): Snapshot {
        val active = activeScreen()
        val historyCount = if (inAltScreen) 0 else scrollback.size
        val all = ArrayList<Line>(historyCount + rows)
        if (!inAltScreen) {
            all.addAll(scrollback)
        }
        for (r in 0 until rows) {
            all.add(Line(active[r].toList()))
        }
        // Trim trailing blank lines below the cursor for cleaner mobile scrolling.
        val minKeep = historyCount + cursorRow + 1
        while (all.size > minKeep && all.last().asString().isEmpty()) {
            all.removeAt(all.lastIndex)
        }
        return Snapshot(
            lines = all,
            cursorRow = historyCount + cursorRow,
            cursorCol = cursorCol.coerceIn(0, cols - 1),
            applicationCursorKeys = applicationCursorKeys,
        )
    }

    private fun activeScreen(): Array<Array<Cell>> =
        if (inAltScreen) (altScreen ?: screen) else screen

    private fun processChar(ch: Char) {
        when (parseState) {
            ParseState.ESC -> {
                when (ch) {
                    '[' -> {
                        csiParams.clear()
                        parseState = ParseState.CSI
                    }
                    ']' -> {
                        oscEsc = false
                        parseState = ParseState.OSC
                    }
                    '(', ')', '*', '+' -> parseState = ParseState.ESC_CHARSET
                    '7' -> {
                        saveCursor()
                        parseState = ParseState.NORMAL
                    }
                    '8' -> {
                        restoreCursor()
                        parseState = ParseState.NORMAL
                    }
                    'M' -> {
                        reverseIndex()
                        parseState = ParseState.NORMAL
                    }
                    'c' -> clearAll()
                    else -> parseState = ParseState.NORMAL
                }
                return
            }
            ParseState.ESC_CHARSET -> {
                parseState = ParseState.NORMAL
                return
            }
            ParseState.OSC -> {
                if (ch == '\u0007' || ch == '\u009C' || (oscEsc && ch == '\\')) {
                    parseState = ParseState.NORMAL
                    oscEsc = false
                } else {
                    oscEsc = (ch == '\u001B')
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
                activeScreen()[cursorRow][cursorCol] = Cell(ch, currentFg, currentBold, currentInverse)
                cursorCol++
            }
        }
    }

    private fun lineFeed() {
        if (cursorRow == scrollBottom) {
            scrollUpRegion(scrollTop, scrollBottom, 1, pushToScrollback = !inAltScreen && scrollTop == 0)
        } else if (cursorRow < rows - 1) {
            cursorRow++
        }
    }

    private fun reverseIndex() {
        if (cursorRow == scrollTop) {
            scrollDownRegion(scrollTop, scrollBottom, 1)
        } else if (cursorRow > 0) {
            cursorRow--
        }
    }

    private fun scrollUpRegion(top: Int, bottom: Int, count: Int, pushToScrollback: Boolean) {
        val grid = activeScreen()
        val n = count.coerceIn(1, bottom - top + 1)
        repeat(n) {
            if (pushToScrollback) {
                scrollback.addLast(Line(grid[top].toList()))
                while (scrollback.size > maxScrollback) scrollback.removeFirst()
            }
            for (r in top until bottom) {
                grid[r] = grid[r + 1]
            }
            grid[bottom] = Array(cols) { Cell() }
        }
    }

    private fun scrollDownRegion(top: Int, bottom: Int, count: Int) {
        val grid = activeScreen()
        val n = count.coerceIn(1, bottom - top + 1)
        repeat(n) {
            for (r in bottom downTo top + 1) {
                grid[r] = grid[r - 1]
            }
            grid[top] = Array(cols) { Cell() }
        }
    }

    private fun saveCursor() {
        savedRow = cursorRow
        savedCol = cursorCol
        savedFg = currentFg
        savedBold = currentBold
        savedInverse = currentInverse
    }

    private fun restoreCursor() {
        cursorRow = savedRow.coerceIn(0, rows - 1)
        cursorCol = savedCol.coerceIn(0, cols - 1)
        currentFg = savedFg
        currentBold = savedBold
        currentInverse = savedInverse
    }

    private fun enterAltScreen(clear: Boolean, saveCur: Boolean) {
        if (saveCur) saveCursor()
        if (!inAltScreen) {
            inAltScreen = true
            altScreen = Array(rows) { Array(cols) { Cell() } }
        } else if (clear) {
            altScreen = Array(rows) { Array(cols) { Cell() } }
        }
        scrollTop = 0
        scrollBottom = rows - 1
        if (clear) {
            cursorRow = 0
            cursorCol = 0
        }
    }

    private fun leaveAltScreen(restoreCur: Boolean) {
        if (inAltScreen) {
            inAltScreen = false
            altScreen = null
        }
        scrollTop = 0
        scrollBottom = rows - 1
        if (restoreCur) restoreCursor()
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
                'h' -> for (p in params) when (p) {
                    1 -> applicationCursorKeys = true
                    47, 1047 -> enterAltScreen(clear = false, saveCur = false)
                    1049 -> enterAltScreen(clear = true, saveCur = true)
                }
                'l' -> for (p in params) when (p) {
                    1 -> applicationCursorKeys = false
                    47, 1047 -> leaveAltScreen(restoreCur = false)
                    1049 -> leaveAltScreen(restoreCur = true)
                }
            }
            return
        }

        val grid = activeScreen()
        when (cmd) {
            'A' -> cursorRow = (cursorRow - p0.coerceAtLeast(1)).coerceAtLeast(0)
            'B' -> cursorRow = (cursorRow + p0.coerceAtLeast(1)).coerceAtMost(rows - 1)
            'C' -> cursorCol = (cursorCol + p0.coerceAtLeast(1)).coerceAtMost(cols - 1)
            'D' -> cursorCol = (cursorCol - p0.coerceAtLeast(1)).coerceAtLeast(0)
            'E' -> {
                cursorRow = (cursorRow + p0.coerceAtLeast(1)).coerceAtMost(rows - 1)
                cursorCol = 0
            }
            'F' -> {
                cursorRow = (cursorRow - p0.coerceAtLeast(1)).coerceAtLeast(0)
                cursorCol = 0
            }
            'G' -> cursorCol = (p0.coerceAtLeast(1) - 1).coerceIn(0, cols - 1)
            'd' -> cursorRow = (p0.coerceAtLeast(1) - 1).coerceIn(0, rows - 1)
            'H', 'f' -> {
                cursorRow = (p0.coerceAtLeast(1) - 1).coerceIn(0, rows - 1)
                cursorCol = (p1.coerceAtLeast(1) - 1).coerceIn(0, cols - 1)
            }
            'r' -> {
                val top = (p0.coerceAtLeast(1) - 1).coerceIn(0, rows - 1)
                val bottom = ((if (p1 == 0) rows else p1) - 1).coerceIn(top, rows - 1)
                scrollTop = top
                scrollBottom = bottom
                cursorRow = 0
                cursorCol = 0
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
            'L' -> if (cursorRow in scrollTop..scrollBottom) {
                scrollDownRegion(cursorRow, scrollBottom, p0.coerceAtLeast(1))
            }
            'M' -> if (cursorRow in scrollTop..scrollBottom) {
                scrollUpRegion(cursorRow, scrollBottom, p0.coerceAtLeast(1), pushToScrollback = false)
            }
            'S' -> scrollUpRegion(scrollTop, scrollBottom, p0.coerceAtLeast(1), pushToScrollback = !inAltScreen && scrollTop == 0)
            'T' -> scrollDownRegion(scrollTop, scrollBottom, p0.coerceAtLeast(1))
            'X' -> clearLineRange(cursorRow, cursorCol, (cursorCol + p0.coerceAtLeast(1)).coerceAtMost(cols))
            'P' -> {
                val count = p0.coerceAtLeast(1)
                val row = grid[cursorRow]
                val c0 = cursorCol.coerceIn(0, cols - 1)
                for (c in c0 until cols) {
                    row[c] = if (c + count < cols) row[c + count] else Cell()
                }
            }
            '@' -> {
                val count = p0.coerceAtLeast(1)
                val row = grid[cursorRow]
                val c0 = cursorCol.coerceIn(0, cols - 1)
                for (c in (cols - 1) downTo c0) {
                    row[c] = if (c - count >= c0) row[c - count] else Cell()
                }
            }
            's' -> saveCursor()
            'u' -> restoreCursor()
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
                    currentInverse = false
                }
                1 -> currentBold = true
                7 -> currentInverse = true
                22 -> currentBold = false
                27 -> currentInverse = false
                in 30..37 -> currentFg = code - 30
                38, 48 -> {
                    val mode = codes.getOrNull(i + 1)
                    if (mode == 5) {
                        val colorIdx = codes.getOrNull(i + 2)
                        if (code == 38 && colorIdx != null && colorIdx in 0..15) {
                            currentFg = colorIdx
                        }
                        i += 2
                    } else if (mode == 2) {
                        i += 4
                    }
                }
                39 -> currentFg = DEFAULT_FG
                in 90..97 -> currentFg = (code - 90) + 8
            }
            i++
        }
    }

    private fun clearLineRange(row: Int, startCol: Int, endCol: Int) {
        val grid = activeScreen()
        val s = startCol.coerceIn(0, cols)
        val e = endCol.coerceIn(s, cols)
        for (c in s until e) grid[row][c] = Cell()
    }

    companion object {
        const val DEFAULT_FG = -1
    }
}
