package com.developersstop.checkmate.engine

/** Side of the board. White moves first and travels toward row 0. */
enum class Color(val fenChar: Char) {
    WHITE('w'),
    BLACK('b');

    val opposite: Color
        get() = if (this == WHITE) BLACK else WHITE

    companion object {
        fun fromFen(c: Char): Color =
            if (c == 'b') BLACK else WHITE

        /** Accepts the reference HTML's 'w' / 'b' prefixes. */
        fun fromPrefix(c: Char): Color =
            if (c == 'b' || c == 'B') BLACK else WHITE
    }
}
