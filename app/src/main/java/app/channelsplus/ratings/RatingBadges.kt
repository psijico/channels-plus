package app.channelsplus.ratings

import app.channelsplus.data.CardStyle
import java.util.Locale

enum class BadgeIcon { Imdb, Tomato, Splat, Popcorn, SpilledPopcorn }

data class Badge(val icon: BadgeIcon, val value: String)

/**
 * Bar: a band across the bottom of a poster. Backdrop: a see-through banner with the title's logo above
 * it. Fade: no scores, only a dark fade from the left, for a launcher's full-screen picture.
 */
enum class RatingsLayout { Bar, Backdrop, Fade }

/** Turns MDBList scores into what a card shows. Only real, positive scores appear; nothing is guessed. */
object RatingBadges {
    // Bump when the poster drawing changes, so launchers fetch the new image.
    private const val STYLE_VERSION = 7
    // Rotten Tomatoes' own cutoff between fresh and rotten, for critics and audience alike.
    private const val FRESH_PERCENT = 60.0
    private val SAFE_NAME = Regex("[a-z]+-\\d+-[0-9a-f]+\\.jpg")

    fun badges(ratings: List<Rating>): List<Badge> = buildList {
        imdb(ratings)?.let { add(Badge(BadgeIcon.Imdb, String.format(Locale.US, "%.1f", it))) }
        critics(ratings)?.let { add(Badge(if (it >= FRESH_PERCENT) BadgeIcon.Tomato else BadgeIcon.Splat, "${it.toInt()}%")) }
        audience(ratings)?.let { add(Badge(if (it >= FRESH_PERCENT) BadgeIcon.Popcorn else BadgeIcon.SpilledPopcorn, "${it.toInt()}%")) }
    }

    /** The line shown under a card's title, such as "IMDb 8.4 · RT 94% · Aud 96%". Null with no scores. */
    fun summary(ratings: List<Rating>): String? = buildList {
        imdb(ratings)?.let { add("IMDb ${String.format(Locale.US, "%.1f", it)}") }
        critics(ratings)?.let { add("RT ${it.toInt()}%") }
        audience(ratings)?.let { add("Aud ${it.toInt()}%") }
    }.takeIf { it.isNotEmpty() }?.joinToString(" · ")

    /**
     * The scores as a line of text to lead a card's description, such as "⭐ 8.4   🍅 94%   🍿 96%", for
     * launchers that show the description right under their own title line. A score below Rotten
     * Tomatoes' fresh cutoff gets a thumbs down, as there is no splat emoji. Null with no scores.
     */
    fun emojiLine(ratings: List<Rating>): String? = buildList {
        imdb(ratings)?.let { add("⭐ ${String.format(Locale.US, "%.1f", it)}") }
        critics(ratings)?.let { add("${if (it >= FRESH_PERCENT) "🍅" else "👎"} ${it.toInt()}%") }
        audience(ratings)?.let { add("${if (it >= FRESH_PERCENT) "🍿" else "👎"} ${it.toInt()}%") }
    }.takeIf { it.isNotEmpty() }?.joinToString("   ")

    /** How a card style draws scores; Google TV keeps its backdrop layout available for a logo-only image. */
    fun layoutFor(style: CardStyle, showRatings: Boolean): RatingsLayout? = when {
        // Google TV art can carry a title logo even when ratings are off.
        style == CardStyle.GoogleTv -> RatingsLayout.Backdrop
        !showRatings -> null
        else -> RatingsLayout.Bar
    }

    /** Changes with the art, the scores and the layout, because launchers cache images by address. */
    fun posterFileName(
        mediaPath: String,
        tmdbId: Long,
        artUrl: String,
        ratings: List<Rating>,
        layout: RatingsLayout,
        logoPath: String? = null,
    ): String = "$mediaPath-$tmdbId-${Integer.toHexString("$artUrl|${summary(ratings)}|$layout|$logoPath|$STYLE_VERSION".hashCode())}.jpg"

    fun isSafeFileName(name: String): Boolean = SAFE_NAME.matches(name)

    private fun imdb(ratings: List<Rating>) = positive(ratings, "imdb", 10.0)
    private fun critics(ratings: List<Rating>) = positive(ratings, "tomatoes", 100.0)
    private fun audience(ratings: List<Rating>) = positive(ratings, "popcorn", 100.0)

    private fun positive(ratings: List<Rating>, source: String, max: Double): Double? =
        ratings.firstOrNull { it.source == source }?.value?.takeIf { it > 0.0 && it <= max }
}
