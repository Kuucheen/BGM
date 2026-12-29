package io.github.kuucheen.bettergithub.app

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import coil3.compose.setSingletonImageLoaderFactory
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.data.ColorMode
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.CalmPlaceholders
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.designsystem.ToastHost
import io.github.kuucheen.bettergithub.core.designsystem.Toaster
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerColors
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.createHttpClient
import io.github.kuucheen.bettergithub.core.ui.LocalRepoTabBarState
import io.github.kuucheen.bettergithub.core.ui.RepoTabBarState
import io.github.kuucheen.bettergithub.core.ui.createImageLoader
import org.koin.compose.koinInject

/** The colors the user chose for the current light or dark mode. */
@Composable
fun appColors(settings: AppSettings = koinInject()): PrimerColors {
    val mode by settings.colorMode.flow.collectAsStateWithLifecycle()
    val light by settings.lightTheme.flow.collectAsStateWithLifecycle()
    val dark by settings.darkTheme.flow.collectAsStateWithLifecycle()
    val contrast by settings.increaseContrast.flow.collectAsStateWithLifecycle()
    val isDark = when (mode) {
        ColorMode.System -> isSystemInDarkTheme()
        ColorMode.Light -> false
        ColorMode.Dark -> true
    }
    val name = if (isDark) dark else light
    val theme = PrimerThemeName.entries.firstOrNull { it.name == name } ?: if (isDark) PrimerThemeName.Dark else PrimerThemeName.Light
    return theme.colors(contrast)
}

/** The whole app. [incomingUrl] is a link the app was opened with; [onUrlHandled] is called once it is on screen. */
@Composable
fun App(incomingUrl: String? = null, onUrlHandled: () -> Unit = {}) {
    setSingletonImageLoaderFactory { createImageLoader(it, createHttpClient()) }
    val accounts = koinInject<AccountManager>()
    val accountState by accounts.state.collectAsStateWithLifecycle()
    PrimerTheme(appColors()) {
        Box(Modifier.fillMaxSize().background(PrimerTheme.colors.background.default)) {
            val scope = rememberCoroutineScope()
            val toaster = remember { Toaster(scope) }
            CompositionLocalProvider(LocalToaster provides toaster) {
                // Everything on screen belongs to one account, so switching starts over with fresh view models.
                key(accountState.activeId) {
                    SignedIn(accounts, accountState.activeId, incomingUrl, onUrlHandled)
                }
            }
            ToastHost(toaster, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 64.dp))
        }
    }
}

@Composable
private fun SignedIn(accounts: AccountManager, accountId: String?, incomingUrl: String?, onUrlHandled: () -> Unit) {
    val navigator = rememberAppNavigator(koinInject(), koinInject(), accounts)
    val uriHandler = remember(navigator) {
        object : UriHandler {
            override fun openUri(uri: String) = navigator.openUrl(uri)
        }
    }
    LaunchedEffect(incomingUrl) {
        // Notifications switch the account right before. The link then belongs to the screens that are about to replace these.
        if (incomingUrl != null && accountId != null && accountId == accounts.state.value.activeId) {
            navigator.openInApp(incomingUrl)
            onUrlHandled()
        }
    }
    CompositionLocalProvider(LocalNavigator provides navigator, LocalUriHandler provides uriHandler) {
        if (accountId == null) {
            SignedOut()
            return@CompositionLocalProvider
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth >= 720.dp) {
                Row {
                    SideBar(navigator)
                    Screens(navigator, Modifier.weight(1f))
                }
            } else {
                Column {
                    Screens(navigator, Modifier.weight(1f))
                    BottomBar(navigator)
                }
            }
        }
    }
}

@Composable
private fun SignedOut() {
    val provider = remember { entryProvider<NavKey>(fallback = ::missingScreen) { features.forEach { it.entries(this) } } }
    NavDisplay(
        backStack = listOf<NavKey>(Route.SignIn()),
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
        entryProvider = provider,
    )
}

@Composable
private fun Screens(navigator: AppNavigator, modifier: Modifier = Modifier) {
    val provider = remember { entryProvider<NavKey>(fallback = ::missingScreen) { features.forEach { it.entries(this) } } }
    // Every tab keeps its own entries, so its screens survive while another tab is visible.
    val entries = navigator.stacks.mapValues { (tab, stack) ->
        key(tab) {
            // Swapping repository tabs replaces the route, but the row of tabs stays in place.
            val bars = stack.associateWith { route ->
                val repo = (route as? Route.InRepo)?.repo
                remember(repo) { if (repo == null) null else RepoTabBarState() }
            }
            rememberDecoratedNavEntries(
                backStack = stack,
                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
                // The same page may be open in several tabs. Each needs a state of its own.
                entryProvider = { route ->
                    val entry = provider(route)
                    val bar = bars[route]
                    NavEntry(route, "$tab ${entry.contentKey}", entry.metadata) {
                        CompositionLocalProvider(LocalRepoTabBarState provides bar) { Screen { entry.Content() } }
                    }
                },
            )
        }
    }
    val home = entries.getValue(AppTab.Home)
    val current = entries.getValue(navigator.tab)
    val visible = navigator.stacks.getValue(navigator.tab).last()
    NavDisplay(
        entries = if (navigator.tab == AppTab.Home) home else home.take(1) + current,
        modifier = modifier,
        transitionSpec = {
            when (navigator.lastChange) {
                ScreenChange.Page -> slideInHorizontally { it / 6 } + fadeIn() togetherWith fadeOut()
                ScreenChange.Tab -> fadeIn() togetherWith fadeOut()
                // Most of the screen stays the same, which any animation would make flicker.
                ScreenChange.Swap -> EnterTransition.None togetherWith ExitTransition.None
            }
        },
        popTransitionSpec = {
            val leave = if (navigator.lastChange == ScreenChange.Tab) fadeOut() else slideOutHorizontally { it / 6 } + fadeOut()
            fadeIn() togetherWith leave
        },
        predictivePopTransitionSpec = { fadeIn() togetherWith slideOutHorizontally { it / 6 } + fadeOut() },
        onBack = { navigator.backFrom(visible) },
    )
}

/** The background hides the screen before this one, which is still there for a moment even without an animation. */
@Composable
private fun Screen(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(PrimerTheme.colors.background.default)) { CalmPlaceholders(content) }
}

private fun missingScreen(key: NavKey): NavEntry<NavKey> = NavEntry(key) { MissingScreen(key as Route) }

/** For the few pages GitHub offers no API for, or that aren't part of the app yet. */
@Composable
private fun MissingScreen(route: Route) {
    val navigator = LocalNavigator.current
    Column(Modifier.fillMaxSize()) {
        TopBar("GitHub", onBack = navigator::back)
        Blankslate("This page is only on the website", icon = Octicons.Browser24) {
            navigator.webUrl(route)?.let { url -> Button("Open in browser", { navigator.openInBrowser(url) }) }
        }
    }
}

@Composable
private fun BottomBar(navigator: AppNavigator) {
    val colors = PrimerTheme.colors
    Column(Modifier.fillMaxWidth().background(colors.component.headerBg)) {
        Divider(color = colors.border.default)
        Row(Modifier.navigationBarsPadding().height(56.dp)) {
            AppTab.entries.forEach { TabButton(it, it == navigator.tab, Modifier.weight(1f).fillMaxHeight()) { navigator.selectTab(it) } }
        }
    }
}

@Composable
private fun SideBar(navigator: AppNavigator) {
    val colors = PrimerTheme.colors
    Row(Modifier.fillMaxHeight().background(colors.component.headerBg)) {
        Column(Modifier.statusBarsPadding().padding(top = 8.dp).width(80.dp), Arrangement.spacedBy(4.dp)) {
            AppTab.entries.forEach { TabButton(it, it == navigator.tab, Modifier.fillMaxWidth().height(64.dp)) { navigator.selectTab(it) } }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(colors.border.default))
    }
}

@Composable
private fun TabButton(tab: AppTab, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = PrimerTheme.colors.foreground
    Column(
        modifier.clickable(role = Role.Tab, onClick = onClick).semantics { this.selected = selected },
        Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Octicon(if (selected) tab.selectedIcon else tab.icon, null, tint = if (selected) colors.accent else colors.muted, size = 22.dp)
        Text(
            tab.title,
            style = PrimerTheme.typography.caption,
            color = if (selected) colors.accent else colors.muted,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}
