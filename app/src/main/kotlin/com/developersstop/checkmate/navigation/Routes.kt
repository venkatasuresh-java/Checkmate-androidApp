package com.developersstop.checkmate.navigation

/**
 * Route names, mirroring the reference's `navigate(screenId)` targets.
 *
 * The web app used bare strings (`'home'`, `'game'`, `'history'`, `'rules'`, `'settings'`) and a
 * single `previousScreen` variable to make the Settings back arrow return where it came from. A
 * navigation back stack does that correctly for every screen, so `previousScreen` is gone.
 *
 * History review carries the record id because replay is opened for one specific stored game;
 * the reference did the same through `openHistoryReview(id)`.
 */
object Routes {
    const val HOME = "home"
    const val GAME = "game"
    const val HISTORY = "history"
    const val RULES = "rules"
    const val SETTINGS = "settings"

    /**
     * Replay of a finished match.
     *
     * @param recordId the [com.developersstop.checkmate.data.local.GameRecordEntity] id.
     */
    const val REVIEW = "review/{recordId}"

    fun review(recordId: Long): String = "review/$recordId"

    /** True when a route is one of the two tabs the bottom bar highlights. */
    fun isHistoryRoute(route: String?): Boolean =
        route != null && (route == HISTORY || route.startsWith("review/"))
}
