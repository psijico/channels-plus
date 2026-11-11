package app.channelsplus.publish

/** Text shown under a card. Launchers such as Projectivy show about two lines and cut the rest. */
object CardText {
    /** About two lines in Projectivy at 1080p. */
    const val MAX_DESCRIPTION = 110
    /** One line in Projectivy at 1080p, with room to spare, for when a line of scores takes the first. */
    const val MAX_DESCRIPTION_UNDER_SCORES = 46
    private val SPACES = Regex("\\s+")
    private val SENTENCE_END = Regex("(?<=[.!?])\\s+")

    /**
     * Keeps whole sentences when they fill most of the space; otherwise cuts at a word and adds an
     * ellipsis, so the launcher never cuts mid-word.
     */
    fun fitDescription(overview: String, max: Int = MAX_DESCRIPTION): String {
        val text = overview.trim().replace(SPACES, " ")
        if (text.length <= max) return text

        var sentences = ""
        for (sentence in text.split(SENTENCE_END)) {
            val next = if (sentences.isEmpty()) sentence else "$sentences $sentence"
            if (next.length > max) break
            sentences = next
        }
        if (sentences.length >= max * 6 / 10) return sentences

        val cut = text.take(max - 1).substringBeforeLast(' ').trimEnd(',', ';', ':', '-', '–', '—', ' ')
        return "$cut…"
    }
}
