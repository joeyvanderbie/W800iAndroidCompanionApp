package io.github.w800companion.protocol

/**
 * Makes text displayable on a 2005 phone font.
 *
 * The W800i renders Latin, Greek and Cyrillic fine, but not emoji or most
 * typographic symbols (they show up as boxes). Emoji runs become a single
 * `*`, typographic punctuation becomes ASCII, and the text is limited in
 * length (keeping the end, which holds the most recent messages).
 */
object HandsetText {
    const val MAX_TEXT = 700
    const val MAX_TITLE = 60

    private val replacements = mapOf(
        '‘' to "'", '’' to "'", '‚' to "'", '‛' to "'",
        '“' to "\"", '”' to "\"", '„' to "\"", '‟' to "\"",
        '–' to "-", '—' to "-", '―' to "-", '−' to "-",
        '…' to "...", '•' to "*", ' ' to " ", ' ' to " ",
        ' ' to " ", ' ' to " ", ' ' to " ",
    )

    /** Characters that are kept as they are, even though they are >= U+2000. */
    private val kept = setOf('€') // euro sign

    /** Invisible characters that are simply removed. */
    private fun isInvisible(cp: Int) =
        cp == 0x200B || cp == 0x200C || cp == 0x200D || cp == 0x2060 || cp == 0xFEFF ||
            cp in 0xFE00..0xFE0F || cp in 0x200E..0x200F || cp in 0x202A..0x202E || cp in 0x2066..0x2069

    fun simplify(input: CharSequence?): String {
        if (input.isNullOrEmpty()) return ""
        val s = input.toString()
        val out = StringBuilder(s.length)
        var lastWasSymbol = false
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            i += Character.charCount(cp)
            if (isInvisible(cp) || cp in 0x1F3FB..0x1F3FF) continue // incl. skin tone modifiers
            if (cp == '\r'.code) continue
            val c = cp.toChar()
            val replacement = if (cp <= 0xFFFF) replacements[c] else null
            when {
                replacement != null -> {
                    out.append(replacement)
                    lastWasSymbol = false
                }
                cp < 0x2000 || (cp <= 0xFFFF && c in kept) -> {
                    out.append(c)
                    lastWasSymbol = false
                }
                else -> {
                    // emoji or other symbol the W800i cannot draw
                    if (!lastWasSymbol) out.append('*')
                    lastWasSymbol = true
                }
            }
        }
        return out.toString().trim()
    }

    fun title(input: CharSequence?): String = simplify(input).replace('\n', ' ').let {
        if (it.length > MAX_TITLE) it.take(MAX_TITLE - 1) + "~" else it
    }

    /** Simplifies and keeps the last [MAX_TEXT] characters. */
    fun text(input: CharSequence?): String {
        val s = simplify(input)
        return if (s.length > MAX_TEXT) "~" + s.takeLast(MAX_TEXT - 1) else s
    }
}
