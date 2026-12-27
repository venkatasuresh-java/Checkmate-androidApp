package com.developersstop.checkmate.ui.history

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.developersstop.checkmate.R
import com.developersstop.checkmate.data.repository.HistoryEntry
import com.developersstop.checkmate.data.repository.HistoryStats
import com.developersstop.checkmate.domain.metrics.PerfTelemetry
import com.developersstop.checkmate.domain.session.EndReason
import com.developersstop.checkmate.domain.session.MatchOutcome
import com.developersstop.checkmate.ui.components.AppCard
import com.developersstop.checkmate.ui.adaptive.maxContentWidthFor
import com.developersstop.checkmate.ui.components.IconIconButton
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.AppShape
import com.developersstop.checkmate.ui.theme.AppType
import com.developersstop.checkmate.ui.theme.CheckmateTheme
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Game history screen — the port of the reference's `#screen-history`.
 *
 * Stats strip, filter control, newest-first record list with a Review action, the 30-game footer and
 * Clear History. The record cards keep the reference's layout: date, players, `outcome • reason`
 * badge, time-control tag and move count on the right.
 *
 * @param perfTelemetry debug-only counters, supplied by the host rather than built here: the screen
 *   owns the measurement, [AppContainer] owns the sink, so a release build with no sink costs nothing.
 */
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    perfTelemetry: PerfTelemetry,
    onBack: () -> Unit,
    onReview: (Long) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val spacing = CheckmateTheme.spacing

    // Lazy-list health: how many cards this visit is about to compose, and how long the first frame
    // after composition took. The end mark is sampled as elapsedRealtime *inside* the frame callback
    // rather than using the frame timestamp it is given — Choreographer's frame time is a nano-based
    // clock, and mixing the two bases silently yields 0 ms. See PerfTelemetry.
    LaunchedEffect(state.loading, state.entries.size, state.filter) {
        // Nothing to measure while Room has not produced a row: the screen is showing the loading
        // placeholder, not the list, and reporting it would log the placeholder's frame time as the
        // list's cost.
        if (state.loading && state.entries.isEmpty()) return@LaunchedEffect
        val composedAt = SystemClock.elapsedRealtime()
        withFrameMillis {
            perfTelemetry.trackLazyList(
                name = "history",
                itemCount = state.entries.size,
                composedAtElapsedMillis = composedAt,
                firstFrameElapsedMillis = SystemClock.elapsedRealtime()
            )
        }
    }

    // Cap the record column so a desktop window does not stretch the reference's phone-width
    // cards across the screen; phones are narrower than the cap so they see no change.
    val maxWidth = maxContentWidthFor(CheckmateTheme.window.widthBand)

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = maxWidth)
            .padding(horizontal = spacing.screenHorizontal, vertical = spacing.screenVertical),
        verticalArrangement = Arrangement.spacedBy(spacing.screenGap)
    ) {
        HistoryTopBar(
            onBack = onBack,
            onCycleFilter = viewModel::cycleFilter,
            filterActive = state.filter != null,
            filterLabel = filterLabel(state.filter)
        )

        StatsStrip(stats = state.stats)

        // The active filter is named on screen. Before this the ☰ button was the only hint, so one
        // tap filtered the list while nothing on screen changed — which read as "history was wiped".
        FilterLine(filter = state.filter, onShowAll = viewModel::clearFilter)

        when {
            // Room has not emitted yet. Rendering "No games yet" here is what made a cold open of
            // this screen look like an empty database for the first second or two.
            state.loading && state.entries.isEmpty() -> LoadingHistory()
            state.entries.isEmpty() ->
                if (state.filter == null) {
                    EmptyHistory()
                } else {
                    NoMatchesFound(filter = state.filter, onShowAll = viewModel::clearFilter)
                }
            // Modifier.weight is a ColumnScope extension, so the weight is applied here at the call
            // site rather than inside HistoryList — that keeps the list filling the space below the
            // strip while the list composable stays reusable outside a Column.
            else -> HistoryList(
                modifier = Modifier.weight(1f),
                state = state,
                onReview = onReview,
                onClearHistory = viewModel::clearHistory
            )
        }
    }
    }
}

@Composable
private fun HistoryTopBar(
    onBack: () -> Unit,
    onCycleFilter: () -> Unit,
    filterActive: Boolean,
    filterLabel: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconIconButton(
            icon = "←",
            onClick = onBack,
            contentDescription = stringResource(R.string.cd_back)
        )
        Text(
            text = stringResource(R.string.game_history),
            style = AppType.ScreenTitle,
            color = AppColors.TextPrimary,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        // A filter in force must be perceivable before the user taps: the accent styling carries the
        // state visually, and the spoken label names it for TalkBack.
        IconIconButton(
            icon = "☰",
            onClick = onCycleFilter,
            highlighted = filterActive,
            contentDescription = stringResource(R.string.filter_by_outcome_desc, filterLabel)
        )
    }
}

/** The active filter, always stated; a clear action when one is in force. */
@Composable
private fun FilterLine(filter: MatchOutcome?, onShowAll: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.filter_label, filterLabel(filter)),
            style = AppType.SettingDesc,
            color = if (filter == null) AppColors.TextMuted else AppColors.Accent
        )
        if (filter != null) {
            Text(
                text = stringResource(R.string.show_all),
                style = AppType.Pill,
                color = AppColors.TextPrimary,
                modifier = Modifier
                    .clip(AppShape.Small)
                    .background(AppColors.BgCardElevated)
                    .border(1.dp, AppColors.BorderAccent)
                    .clickable(onClick = onShowAll)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            )
        }
    }
}

/** `.stats-strip`: Total • White wins • Black wins • Draws, computed from the database. */
@Composable
private fun StatsStrip(stats: HistoryStats) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AppShape.Small)
            .background(AppColors.BgCard)
            .border(1.dp, AppColors.BorderSubtle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = stringResource(R.string.total_games, stats.total),
            style = AppType.SettingDesc,
            color = AppColors.TextSecondary
        )
        Text(
            text = stringResource(R.string.white_wins, stats.whiteWins),
            style = AppType.SettingDesc,
            color = AppColors.TextSecondary
        )
        Text(
            text = stringResource(R.string.black_wins, stats.blackWins),
            style = AppType.SettingDesc,
            color = AppColors.TextSecondary
        )
        Text(
            text = stringResource(R.string.draws, stats.draws),
            style = AppType.SettingDesc,
            color = AppColors.TextSecondary
        )
    }
}

/**
 * The record list.
 *
 * `contentType` is set explicitly on every item. The `items` overload defaults it to the item itself
 * (`{ it }`), so with distinct [HistoryEntry] values Compose saw a different content type per row and
 * could not recycle a composed card while scrolling — each row was composed fresh. Two fixed content
 * types also keep a card and the footer in separate pools, so a footer is never reused as a card.
 */
@Composable
private fun HistoryList(
    modifier: Modifier,
    state: HistoryUiState,
    onReview: (Long) -> Unit,
    onClearHistory: () -> Unit
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        items(
            items = state.entries,
            key = { it.id },
            contentType = { "history-card" }
        ) { entry ->
            HistoryCard(entry = entry, onReview = { onReview(entry.id) })
        }

        item(contentType = "history-footer") {
            FooterNote(count = state.entries.size, onClearHistory = onClearHistory)
        }
    }
}

/** First frame after this destination exists but before Room has produced a row. */
@Composable
private fun LoadingHistory() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            color = AppColors.Accent,
            strokeWidth = 2.dp
        )
        Text(
            text = stringResource(R.string.history_loading),
            style = AppType.Body,
            color = AppColors.TextSecondary
        )
    }
}

@Composable
private fun EmptyHistory() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("🕒", fontSize = 32.sp)
        Text(
            text = stringResource(R.string.history_empty_title),
            style = AppType.CardTitle,
            color = AppColors.TextPrimary
        )
        Text(
            text = stringResource(R.string.history_empty_body),
            style = AppType.Body,
            color = AppColors.TextSecondary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

/**
 * A filter matched nothing. Distinct from [EmptyHistory]: the records exist, this query does not
 * select them, so the message names the filter and offers a way out that is not four taps through
 * the cycle.
 */
@Composable
private fun NoMatchesFound(filter: MatchOutcome?, onShowAll: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.no_matches_found_for, filterLabel(filter)),
            style = AppType.CardTitle,
            color = AppColors.TextPrimary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Text(
            text = stringResource(R.string.show_all),
            style = AppType.Pill,
            color = AppColors.OnAccent,
            modifier = Modifier
                .clip(AppShape.Small)
                .background(AppColors.Accent)
                .clickable(onClick = onShowAll)
                .padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

/** `.history-card`: date, players, result badge, time-control tag, move count, Review action. */
@Composable
private fun HistoryCard(entry: HistoryEntry, onReview: () -> Unit) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                text = formatDate(entry.playedAtEpochMillis),
                style = AppType.SettingDesc,
                color = AppColors.TextMuted
            )
            Text(
                text = stringResource(
                    R.string.players_vs,
                    entry.whiteName,
                    entry.blackName
                ),
                style = AppType.PlayerName,
                color = AppColors.TextPrimary
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ResultBadge(outcome = entry.outcome, reason = entry.reason)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "⏱ ${entry.timeControl}",
                    style = AppType.SettingDesc,
                    color = AppColors.TextSecondary
                )
                Text(
                    text = pluralStringResource(R.plurals.moves_count, entry.moves, entry.moves),
                    style = AppType.SettingDesc,
                    color = AppColors.TextSecondary
                )
                Box(
                    modifier = Modifier
                        .clip(AppShape.Small)
                        .background(AppColors.BgApp)
                        .border(1.dp, AppColors.BorderSubtle)
                        .clickable(onClick = onReview)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.review_action) + " →",
                        style = AppType.Pill,
                        color = AppColors.TextPrimary
                    )
                }
            }
        }
    }
}

/** `.result-badge`: accent-filled for a win, muted for a draw. */
@Composable
private fun ResultBadge(outcome: MatchOutcome, reason: EndReason) {
    val isDraw = outcome == MatchOutcome.DRAW
    val background = if (isDraw) AppColors.BgCardElevated else AppColors.Accent
    val textColor = if (isDraw) AppColors.TextSecondary else AppColors.OnAccent

    Text(
        text = stringResource(R.string.outcome_and_reason, outcome.label, reason.label),
        style = AppType.Pill,
        color = textColor,
        modifier = Modifier
            .clip(AppShape.Small)
            .background(background)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    )
}

@Composable
private fun FooterNote(count: Int, onClearHistory: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = pluralStringResource(R.plurals.showing_last_matches, count, count) + " ",
            style = AppType.SettingDesc,
            color = AppColors.TextMuted
        )
        Text(
            text = stringResource(R.string.clear_history),
            style = AppType.SettingDesc,
            color = AppColors.TextSecondary,
            modifier = Modifier
                .clip(AppShape.Small)
                .clickable(onClick = onClearHistory)
                .padding(4.dp)
        )
    }
}

/**
 * Label for the active filter, resolved from string resources.
 *
 * The ViewModel exposes [HistoryUiState.filterLabelRes] rather than a String: the label is UI copy,
 * so it belongs in strings.xml next to the filter chip it names, and a resource id is assertable in a
 * JVM unit test without Compose or Robolectric.
 */
@Composable
private fun filterLabel(filter: MatchOutcome?): String =
    stringResource(HistoryUiState.filterLabelResFor(filter))

/**
 * Date label in the reference's spirit — "Today, 7:45 PM" / "Yesterday, 3:20 PM" / "Dec 12, 6:15 PM".
 *
 * Re-deriving the label at render time is why the entity stores an epoch millis rather than a
 * pre-formatted string: the web build stored "Today, 7:45 PM" permanently, so yesterday's game read
 * as "Today" forever.
 */
private fun formatDate(epochMillis: Long): String {
    val format = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = epochMillis }

    val dayDiff = daysBetween(then, now)
    val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(epochMillis))
    return when (dayDiff) {
        0 -> "Today, $time"
        1 -> "Yesterday, $time"
        else -> format.format(Date(epochMillis))
    }
}

private fun daysBetween(earlier: Calendar, later: Calendar): Int {
    val a = earlier.clone() as Calendar
    val b = later.clone() as Calendar
    a.set(Calendar.HOUR_OF_DAY, 0)
    a.set(Calendar.MINUTE, 0)
    a.set(Calendar.SECOND, 0)
    a.set(Calendar.MILLISECOND, 0)
    b.set(Calendar.HOUR_OF_DAY, 0)
    b.set(Calendar.MINUTE, 0)
    b.set(Calendar.SECOND, 0)
    b.set(Calendar.MILLISECOND, 0)
    return ((b.timeInMillis - a.timeInMillis) / (24L * 60 * 60 * 1000)).toInt()
}
