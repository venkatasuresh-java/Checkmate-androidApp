package com.developersstop.checkmate.ui.rules

import androidx.annotation.StringRes
import com.developersstop.checkmate.R

/**
 * Rule-card content, transcribed 1:1 from the reference's five `#screen-rules` cards.
 *
 * The reference tagged each card with a space-separated `data-cats` attribute
 * (`"pieces basics"`, `"special basics"` etc.) and `filterRules(cat)` showed a card when its list
 * contained the selected category. [Card.categories] is that list.
 */
object RuleContent {

    /** The four filter pills, in the reference's order. */
    enum class Category(@StringRes val labelRes: Int) {
        BASICS(R.string.cat_basics),
        PIECES(R.string.cat_pieces),
        SPECIAL(R.string.cat_special),
        ENDGAME(R.string.cat_endgame)
    }

    data class Card(
        @StringRes val titleRes: Int,
        /** Paragraph body, when the card has one. */
        @StringRes val bodyRes: Int? = null,
        /** Bullet lines, when the card is a list. */
        @StringRes val bulletRes: List<Int>? = null,
        /** Optional tag pill under the body, as the first card's "Setup Basics". */
        @StringRes val tagRes: Int? = null,
        val categories: List<Category>
    )

    val cards = listOf(
        Card(
            titleRes = R.string.rule_board_title,
            bodyRes = R.string.rule_board_body,
            tagRes = R.string.rule_tag_setup,
            categories = listOf(Category.BASICS)
        ),
        Card(
            titleRes = R.string.rule_movement_title,
            bulletRes = listOf(
                R.string.rule_pawn_move,
                R.string.rule_knight_move,
                R.string.rule_slider_move,
                R.string.rule_qk_move
            ),
            categories = listOf(Category.BASICS, Category.PIECES)
        ),
        Card(
            titleRes = R.string.rule_special_title,
            bulletRes = listOf(
                R.string.rule_castling,
                R.string.rule_en_passant,
                R.string.rule_promotion
            ),
            categories = listOf(Category.BASICS, Category.SPECIAL)
        ),
        Card(
            titleRes = R.string.rule_check_title,
            bulletRes = listOf(
                R.string.rule_check,
                R.string.rule_checkmate,
                R.string.rule_stalemate
            ),
            categories = listOf(Category.BASICS, Category.ENDGAME)
        ),
        Card(
            titleRes = R.string.rule_draws_title,
            bodyRes = R.string.rule_draws_body,
            categories = listOf(Category.BASICS, Category.ENDGAME)
        )
    )
}
