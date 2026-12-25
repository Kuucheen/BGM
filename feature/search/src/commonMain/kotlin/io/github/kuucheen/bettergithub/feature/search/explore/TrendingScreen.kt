package io.github.kuucheen.bettergithub.feature.search.explore

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.search.ExternalNote
import io.github.kuucheen.bettergithub.feature.search.FilterChips
import io.github.kuucheen.bettergithub.feature.search.RepositoryRow
import io.github.kuucheen.bettergithub.feature.search.query.languageFilter
import io.github.kuucheen.bettergithub.feature.search.results.RepositoryResult
import org.koin.compose.viewmodel.koinViewModel

private val filters = listOf(languageFilter)

@Composable
fun TrendingScreen(model: TrendingModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    val list by model.list.collectAsStateWithLifecycle()
    ShowMessages(model)

    fun openWebsite() {
        val url = navigator.webUrl(Route.Trending) ?: return
        navigator.openInBrowser(trendingPage(url, list.period, list.filters.value("language")))
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("Trending", onBack = navigator::back) {
            IconButton(Octicons.LinkExternal16, "Open in browser", ::openWebsite, iconSize = 18.dp)
        }
        SegmentedControl(
            options = TrendingPeriod.entries.map { it.title },
            selectedIndex = list.period.ordinal,
            onSelect = { model.show(period = TrendingPeriod.entries[it]) },
            modifier = Modifier.padding(horizontal = 16.dp).padding(top = 12.dp),
        )
        FilterChips(filters, list.filters, onChange = { model.show(filters = it) })
        key(list.repositories) {
            PagedList(
                pager = list.repositories,
                key = RepositoryResult::id,
                contentPadding = PaddingValues(bottom = 16.dp),
                header = {
                    item(key = "source") {
                        ExternalNote(
                            text = "New repositories with the most stars. GitHub has no API for its own trending page.",
                            link = "See github.com/trending",
                            onClick = ::openWebsite,
                            modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
                        )
                    }
                },
                empty = {
                    Blankslate("Nothing new here", description = "Try a longer period or another language.", icon = Octicons.Flame24)
                },
            ) { RepositoryRow(it, model) }
        }
    }
}
