package io.github.lutin11.launchermodular.ui

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.first

/**
 * Vertical pull-to-refresh container used by the pages with a list or a grid.
 * It does not replace the toolbar refresh icon: both triggers call the same
 * explicit reload.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RefreshableBox(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val state = rememberPullToRefreshState()
    // The Material3 indicator is driven by the pull state, which is not always
    // brought back to rest: a refresh that ends before the threshold animation
    // was drawn, or a list whose content changes while refreshing (opening a
    // folder), can leave the indicator on screen. Once the refresh is over,
    // wait for any running animation and force the state back to rest.
    LaunchedEffect(refreshing) {
        if (refreshing)
            return@LaunchedEffect
        snapshotFlow { state.isAnimating }.first { !it }
        state.snapTo(0f)
    }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        state = state,
        modifier = modifier,
        content = content
    )
}
