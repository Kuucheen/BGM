package io.github.kuucheen.bettergithub.app.widgets

import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.feature.widgets.WidgetKey
import io.github.kuucheen.bettergithub.feature.widgets.WidgetKind
import io.github.kuucheen.bettergithub.feature.widgets.WidgetSetup
import io.github.kuucheen.bettergithub.feature.widgets.WidgetStore
import io.github.kuucheen.bettergithub.feature.widgets.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Keeps the widgets on the home screen in line with GitHub, the account and the settings of the app. */
class WidgetSync(
    private val accounts: AccountManager,
    private val settings: AppSettings,
    private val store: WidgetStore,
    private val updater: WidgetUpdater,
    private val host: WidgetHost,
) {
    /** Follows the account and the colors for as long as the app runs. See [refresh] for [everything]. */
    fun start(scope: CoroutineScope, everything: Boolean = false) {
        val account = accounts.state.map { it.activeId }.distinctUntilChanged()
        val colors = with(settings) {
            combine(colorMode.flow, lightTheme.flow, darkTheme.flow, increaseContrast.flow) { mode, light, dark, contrast ->
                listOf<Any>(mode, light, dark, contrast)
            }
        }
        scope.launch {
            combine(account, colors, ::Pair).collect { (accountId) ->
                val isNewAccount = withContext(Dispatchers.Default) { store.setup()?.accountId != accountId }
                if (setUp()) host.redraw()
                if (isNewAccount) refresh(everything)
            }
        }
    }

    /**
     * Loads what the widgets show. With [everything], also what other widgets would show if somebody added them. Returns false if it is
     * worth to try again.
     */
    suspend fun refresh(everything: Boolean = false): Boolean {
        setUp(if (everything) updater.repositories() else store.setup()?.repositories.orEmpty())
        val others = if (everything) WidgetKind.entries.filterNot { it.needsRepository }.map { WidgetKey(it) } else emptyList()
        val isComplete = withContext(Dispatchers.Default) { updater.update(host.installed() + others) }
        host.redraw()
        return isComplete
    }

    private suspend fun setUp(repositories: List<String>? = null): Boolean = withContext(Dispatchers.Default) {
        val account = accounts.state.value.active
        val (light, dark) = widgetPalettes(settings)
        val known = store.setup()?.takeIf { it.accountId == account?.id }?.repositories
        store.setUp(WidgetSetup(account?.id, (account?.host ?: GitHubHost.GitHubCom).webUrl, light, dark, repositories ?: known.orEmpty()))
    }
}
