package com.ainux.terminal

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max
import kotlin.math.min

/** A styled run inside a terminal line. Colours are ARGB ints; null means the default. */
data class TerminalSpan(
    val start: Int,
    val end: Int,
    val foreground: Int? = null,
    val background: Int? = null,
    val bold: Boolean = false,
    val underline: Boolean = false
)

data class TerminalLine(val text: String, val spans: List<TerminalSpan>)

/** The xterm 16 colour palette plus the 256 colour cube used by the emulator. */
object AnsiPalette {
    const val DEFAULT_FG = 0xFFE6E6E6.toInt()
    const val DEFAULT_BG = 0xFF101418.toInt()

    val basic = intArrayOf(
        0xFF000000.toInt(), 0xFFCD3131.toInt(), 0xFF0DBC79.toInt(), 0xFFE5E510.toInt(),
        0xFF2472C8.toInt(), 0xFFBC3FBC.toInt(), 0xFF11A8CD.toInt(), 0xFFE5E5E5.toInt()
    )

    val bright = intArrayOf(
        0xFF666666.toInt(), 0xFFF14C4C.toInt(), 0xFF23D18B.toInt(), 0xFFF5F543.toInt(),
        0xFF3B8EEA.toInt(), 0xFFD670D6.toInt(), 0xFF29B8DB.toInt(), 0xFFFFFFFF.toInt()
    )

    private val cube = IntArray(216) { index ->
        val r = (index / 36) % 6
        val g = (index / 6) % 6
        val b = index % 6
        val value = { step: Int -> if (step == 0) 0 else 55 + step * 40 }
        0xFF000000.toInt() or (value(r) shl 16) or (value(g) shl 8) or value(b)
    }

    private val greys = IntArray(24) { index ->
        val level = 8 + index * 10
        0xFF000000.toInt() or (level shl 16) or (level shl 8) or level
    }

    fun xterm256(index: Int): Int = when {
        index < 8 -> basic[index]
        index < 16 -> bright[index - 8]
        index < 232 -> cube[index - 16]
        else -> greys[(index - 232).coerceIn(0, 23)]
    }
}

private data class Attr(
    val fg: Int? = null,
    val bg: Int? = null,
    val bold: Boolean = false,
    val underline: Boolean = false
)

private class Row {
    private val chars = StringBuilder()
    private val attrs = ArrayList<Attr>()

    val length: Int get() = chars.length

    fun text(): String = chars.toString()

    /**
     * Keeps the attribute list the same length as the text. Every entry point calls it, so a row can
     * never index past `attrs` even if an earlier edit left the two out of step.
     */
    private fun sync() {
        while (attrs.size < chars.length) attrs.add(Attr())
        while (attrs.size > chars.length) attrs.removeAt(attrs.size - 1)
    }

    fun put(index: Int, char: Char, attr: Attr) {
        sync()
        while (chars.length <= index) {
            chars.append(' ')
            attrs.add(Attr())
        }
        chars.setCharAt(index, char)
        attrs[index] = attr
    }

    fun insert(index: Int, char: Char, attr: Attr) {
        sync()
        val at = index.coerceIn(0, chars.length)
        chars.insert(at, char)
        attrs.add(at, attr)
    }

    fun deleteAt(index: Int) {
        sync()
        if (index in 0 until chars.length) {
            chars.deleteCharAt(index)
            attrs.removeAt(index)
        }
    }

    fun truncate(length: Int) {
        sync()
        val target = length.coerceIn(0, chars.length)
        chars.setLength(target)
        while (attrs.size > target) attrs.removeAt(attrs.size - 1)
    }

    fun fill(from: Int, to: Int, attr: Attr) {
        for (index in from..to) put(index, ' ', attr)
    }

    fun clear() = truncate(0)

    fun spans(): List<TerminalSpan> {
        sync()
        val out = ArrayList<TerminalSpan>()
        if (attrs.isEmpty()) return out
        var start = 0
        var current = attrs[0]
        for (index in 1..attrs.size) {
            val next = if (index < attrs.size) attrs[index] else null
            if (next == null || next != current) {
                if (current != Attr()) {
                    out.add(TerminalSpan(start, index, current.fg, current.bg, current.bold, current.underline))
                }
                start = index
                if (next != null) current = next
            }
        }
        return out
    }
}

private class Screen(private val screenRows: Int, val maxRows: Int) {
    val rows = ArrayList<Row>()

    init {
        repeat(screenRows) { rows.add(Row()) }
    }

    val top: Int get() = max(0, rows.size - screenRows)
    val bottom: Int get() = rows.size - 1

    fun appendRow() {
        rows.add(Row())
        while (rows.size > maxRows) rows.removeAt(0)
    }
}

/**
 * A small VT100/xterm subset used to render the shell output.
 *
 * Supported: CR/LF/BS/TAB, cursor movement (CSI A/B/C/D/E/F/G/H/f), erase display and line
 * (CSI J/K), insert/delete lines and characters (L/M/P/@/X), SGR colours (16, 256 and truecolor),
 * save/restore cursor, the alternate screen buffer (CSI ?1049h/l) and the reverse index (ESC M).
 * Scroll regions, mouse reporting, reflow and wide characters are not implemented - see TODO.md.
 */
class TerminalEmulator(
    val columns: Int = 100,
    private val screenRows: Int = 40,
    private val maxScrollback: Int = 2000
) {

    private val main = Screen(screenRows, screenRows + maxScrollback)
    private val alt = Screen(screenRows, screenRows)
    private var screen = main
    private var cursorRow = main.bottom
    private var cursorCol = 0
    private var attr = Attr()
    private var savedCursor: Pair<Int, Int>? = null
    private var savedMainCursor: Pair<Int, Int>? = null

    private val _altScreen = MutableStateFlow(false)
    val altScreen: StateFlow<Boolean> = _altScreen.asStateFlow()

    /**
     * Guards the screen buffers. The reader thread writes shell output, the publisher thread takes
     * snapshots every 70 ms and the UI thread clears or appends system lines, so without this lock
     * `StringBuilder` / `ArrayList` are mutated while they are being iterated.
     */
    private val lock = Any()

    @Volatile
    var revision: Long = 0L
        private set

    private var state = STATE_GROUND
    private val params = ArrayList<Int>()
    private var paramValue = -1
    private var privateMarker: Char? = null
    private val oscBuffer = StringBuilder()

    fun write(text: String): Unit = synchronized(lock) {
        var index = 0
        while (index < text.length) {
            val char = text[index]
            when (state) {
                STATE_GROUND -> handleGround(char)
                STATE_ESC -> handleEsc(char)
                STATE_CSI -> handleCsi(char)
                STATE_OSC -> handleOsc(char)
                STATE_OSC_ESC -> {
                    state = STATE_GROUND
                    oscBuffer.setLength(0)
                }
                STATE_CHARSET -> state = STATE_GROUND
            }
            index++
        }
        revision++
    }

    fun lines(): List<TerminalLine> = synchronized(lock) {
        screen.rows.map { TerminalLine(it.text(), it.spans()) }
    }

    /** Revision and lines read in one step, so the publisher never mixes two different states. */
    fun snapshot(): Pair<Long, List<TerminalLine>> = synchronized(lock) {
        revision to screen.rows.map { TerminalLine(it.text(), it.spans()) }
    }

    fun plainText(): String = synchronized(lock) {
        screen.rows.joinToString("\n") { it.text() }
    }

    fun clear(): Unit = synchronized(lock) {
        main.rows.clear()
        repeat(screenRows) { main.rows.add(Row()) }
        alt.rows.forEach { it.clear() }
        screen = main
        cursorRow = main.bottom
        cursorCol = 0
        attr = Attr()
        state = STATE_GROUND
        params.clear()
        paramValue = -1
        privateMarker = null
        oscBuffer.setLength(0)
        _altScreen.value = false
        revision++
    }

    private fun handleGround(char: Char) {
        when {
            char == '\u001B' -> state = STATE_ESC
            char == '\r' -> cursorCol = 0
            char == '\n' -> lineFeed()
            char == '\b' -> cursorCol = max(0, cursorCol - 1)
            char == '\t' -> cursorCol = min(columns - 1, ((cursorCol / 8) + 1) * 8)
            char.code < 0x20 -> Unit
            else -> putChar(char)
        }
    }

    private fun putChar(char: Char) {
        if (cursorCol >= columns) {
            cursorCol = 0
            lineFeed()
        }
        screen.rows[cursorRow].put(cursorCol, char, attr)
        cursorCol++
    }

    private fun lineFeed() {
        if (cursorRow >= screen.bottom) {
            screen.appendRow()
            cursorRow = screen.bottom
        } else {
            cursorRow++
        }
    }

    private fun handleEsc(char: Char) {
        when (char) {
            '[' -> {
                state = STATE_CSI
                params.clear()
                paramValue = -1
                privateMarker = null
            }
            ']' -> {
                state = STATE_OSC
                oscBuffer.setLength(0)
            }
            '(', ')', '*', '+' -> state = STATE_CHARSET
            '7' -> {
                savedCursor = cursorRow to cursorCol
                state = STATE_GROUND
            }
            '8' -> {
                savedCursor?.let { cursorRow = clampRow(it.first); cursorCol = clampCol(it.second) }
                state = STATE_GROUND
            }
            'M' -> {
                reverseIndex()
                state = STATE_GROUND
            }
            'D' -> {
                lineFeed()
                state = STATE_GROUND
            }
            'E' -> {
                cursorCol = 0
                lineFeed()
                state = STATE_GROUND
            }
            else -> state = STATE_GROUND
        }
    }

    private fun handleOsc(char: Char) {
        when (char) {
            '\u0007' -> {
                state = STATE_GROUND
                oscBuffer.setLength(0)
            }
            '\u001B' -> state = STATE_OSC_ESC
            else -> if (oscBuffer.length < 256) oscBuffer.append(char)
        }
    }

    private fun handleCsi(char: Char) {
        when {
            char in '0'..'9' -> {
                paramValue = (if (paramValue < 0) 0 else min(paramValue * 10, 9999)) + (char - '0')
            }
            char == ';' || char == ':' -> {
                params.add(paramValue)
                paramValue = -1
            }
            char == '?' || char == '>' || char == '<' || char == '=' -> privateMarker = char
            char.code in 0x20..0x2F -> Unit
            char.code >= 0x40 -> {
                if (paramValue >= 0) params.add(paramValue)
                dispatchCsi(char)
                state = STATE_GROUND
                params.clear()
                paramValue = -1
                privateMarker = null
            }
            else -> {
                state = STATE_GROUND
                params.clear()
                paramValue = -1
            }
        }
    }

    private fun arg(index: Int, default: Int = 1): Int {
        val value = params.getOrNull(index) ?: -1
        return if (value < 0) default else value
    }

    private fun dispatchCsi(final: Char) {
        when (final) {
            'A' -> cursorRow = clampRow(cursorRow - arg(0))
            'B' -> cursorRow = clampRow(cursorRow + arg(0))
            'C' -> cursorCol = clampCol(cursorCol + arg(0))
            'D' -> cursorCol = clampCol(cursorCol - arg(0))
            'E' -> {
                cursorRow = clampRow(cursorRow + arg(0))
                cursorCol = 0
            }
            'F' -> {
                cursorRow = clampRow(cursorRow - arg(0))
                cursorCol = 0
            }
            'G', '`' -> cursorCol = clampCol(arg(0) - 1)
            'H', 'f' -> {
                cursorRow = clampRow(screen.top + arg(0) - 1)
                cursorCol = clampCol(arg(1) - 1)
            }
            'J' -> eraseInDisplay(arg(0, 0))
            'K' -> eraseInLine(arg(0, 0))
            'L' -> insertLines(arg(0))
            'M' -> deleteLines(arg(0))
            'P' -> repeat(arg(0)) { screen.rows[cursorRow].deleteAt(cursorCol) }
            '@' -> repeat(arg(0)) { screen.rows[cursorRow].insert(cursorCol, ' ', attr) }
            'X' -> screen.rows[cursorRow].fill(cursorCol, cursorCol + arg(0) - 1, Attr())
            'S' -> repeat(arg(0)) {
                screen.appendRow()
                cursorRow = clampRow(cursorRow - 1)
            }
            'T' -> repeat(arg(0)) { reverseIndexAtScreenTop() }
            'm' -> applySgr()
            's' -> savedCursor = cursorRow to cursorCol
            'u' -> savedCursor?.let { cursorRow = clampRow(it.first); cursorCol = clampCol(it.second) }
            'h', 'l' -> if (privateMarker == '?') handlePrivateMode(final == 'h')
            else -> Unit
        }
    }

    private fun handlePrivateMode(enable: Boolean) {
        when (arg(0, 0)) {
            1049, 1047, 47 -> if (enable) enterAltScreen() else leaveAltScreen()
            else -> Unit
        }
    }

    private fun enterAltScreen() {
        if (_altScreen.value) return
        savedMainCursor = cursorRow to cursorCol
        alt.rows.forEach { it.clear() }
        screen = alt
        cursorRow = alt.top
        cursorCol = 0
        attr = Attr()
        _altScreen.value = true
    }

    private fun leaveAltScreen() {
        if (!_altScreen.value) return
        screen = main
        savedMainCursor?.let {
            cursorRow = clampRow(it.first)
            cursorCol = clampCol(it.second)
        }
        _altScreen.value = false
    }

    private fun eraseInDisplay(mode: Int) {
        when (mode) {
            0 -> {
                screen.rows[cursorRow].truncate(cursorCol)
                for (row in cursorRow + 1..screen.bottom) screen.rows[row].clear()
            }
            1 -> {
                for (row in screen.top until cursorRow) screen.rows[row].clear()
                screen.rows[cursorRow].fill(0, cursorCol, Attr())
            }
            else -> {
                for (row in screen.top..screen.bottom) screen.rows[row].clear()
                if (mode == 3) {
                    main.rows.forEach { it.clear() }
                    cursorRow = screen.top
                    cursorCol = 0
                }
            }
        }
    }

    private fun eraseInLine(mode: Int) {
        val row = screen.rows[cursorRow]
        when (mode) {
            0 -> row.truncate(cursorCol)
            1 -> row.fill(0, cursorCol, Attr())
            else -> row.clear()
        }
    }

    private fun insertLines(count: Int) {
        repeat(count) {
            screen.rows.add(cursorRow, Row())
            while (screen.rows.size > screen.maxRows) screen.rows.removeAt(screen.rows.size - 1)
        }
    }

    private fun deleteLines(count: Int) {
        repeat(count) {
            if (cursorRow <= screen.bottom) {
                screen.rows.removeAt(cursorRow)
                screen.rows.add(Row())
            }
        }
    }

    private fun reverseIndex() {
        if (cursorRow > screen.top) cursorRow-- else reverseIndexAtScreenTop()
    }

    private fun reverseIndexAtScreenTop() {
        screen.rows.add(screen.top, Row())
        while (screen.rows.size > screen.maxRows) screen.rows.removeAt(screen.rows.size - 1)
    }

    private fun applySgr() {
        if (params.isEmpty()) {
            attr = Attr()
            return
        }
        var index = 0
        while (index < params.size) {
            when (val code = params[index]) {
                0 -> attr = Attr()
                1 -> attr = attr.copy(bold = true)
                4 -> attr = attr.copy(underline = true)
                22 -> attr = attr.copy(bold = false)
                24 -> attr = attr.copy(underline = false)
                in 30..37 -> attr = attr.copy(fg = AnsiPalette.basic[code - 30])
                in 90..97 -> attr = attr.copy(fg = AnsiPalette.bright[code - 90])
                39 -> attr = attr.copy(fg = null)
                in 40..47 -> attr = attr.copy(bg = AnsiPalette.basic[code - 40])
                in 100..107 -> attr = attr.copy(bg = AnsiPalette.bright[code - 100])
                49 -> attr = attr.copy(bg = null)
                38, 48 -> {
                    val foreground = code == 38
                    when (params.getOrNull(index + 1)) {
                        5 -> {
                            val color = AnsiPalette.xterm256(params.getOrNull(index + 2) ?: 0)
                            attr = if (foreground) attr.copy(fg = color) else attr.copy(bg = color)
                            index += 2
                        }
                        2 -> {
                            val red = params.getOrNull(index + 2) ?: 0
                            val green = params.getOrNull(index + 3) ?: 0
                            val blue = params.getOrNull(index + 4) ?: 0
                            val color = 0xFF000000.toInt() or ((red and 0xFF) shl 16) or ((green and 0xFF) shl 8) or (blue and 0xFF)
                            attr = if (foreground) attr.copy(fg = color) else attr.copy(bg = color)
                            index += 4
                        }
                    }
                }
            }
            index++
        }
    }

    private fun clampRow(row: Int): Int = row.coerceIn(screen.top, screen.bottom)

    private fun clampCol(col: Int): Int = col.coerceIn(0, columns - 1)

    private companion object {
        const val STATE_GROUND = 0
        const val STATE_ESC = 1
        const val STATE_CSI = 2
        const val STATE_OSC = 3
        const val STATE_OSC_ESC = 4
        const val STATE_CHARSET = 5
    }
}
