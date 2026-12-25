package io.github.kuucheen.bettergithub.feature.insights.shared

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

/** The pages opened within one route, the visible one last. View models are shared by all of them. */
@Stable
internal class PageStack<P : Any>(pages: List<P>) {
    val pages = mutableStateListOf<P>().apply { addAll(pages) }

    fun open(page: P) {
        if (pages.last() != page) pages.add(page)
    }

    fun back() {
        if (pages.size > 1) pages.removeAt(pages.lastIndex)
    }
}

/** Starts with [start], and with [target] on top if a link leads to a certain page. */
@Composable
internal inline fun <reified P : Any> rememberPageStack(start: P, target: P? = null): PageStack<P> =
    rememberPageStack(listOfNotNull(start, target.takeIf { it != start }), serializer<P>())

@Composable
internal fun <P : Any> rememberPageStack(start: List<P>, serializer: KSerializer<P>): PageStack<P> = rememberSaveable(
    saver = listSaver(
        save = { stack -> stack.pages.map { Json.encodeToString(serializer, it) } },
        restore = { saved -> PageStack(saved.map { Json.decodeFromString(serializer, it) }) },
    ),
) { PageStack(start) }

/** Shows the current page of [stack], with the same animations and back gesture as between the screens of the app. */
@Composable
internal fun <P : Any> PageHost(stack: PageStack<P>, content: @Composable (P) -> Unit) {
    NavDisplay(
        backStack = stack.pages,
        onBack = stack::back,
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
        transitionSpec = { slideInHorizontally { it / 6 } + fadeIn() togetherWith fadeOut() },
        popTransitionSpec = { fadeIn() togetherWith slideOutHorizontally { it / 6 } + fadeOut() },
        predictivePopTransitionSpec = { fadeIn() togetherWith slideOutHorizontally { it / 6 } + fadeOut() },
        entryProvider = { page -> NavEntry(page) { content(page) } },
    )
}

/** The frame of a page below the main screen of a tab. [webPath] continues the address of the repository. */
@Composable
internal fun RepoPage(
    repo: RepoId,
    title: String,
    webPath: String,
    onBack: () -> Unit,
    menu: List<MenuItem> = emptyList(),
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val navigator = LocalNavigator.current
    val url = "${navigator.webUrl(Route.Repo(repo))}/$webPath"
    Column(Modifier.fillMaxSize()) {
        TopBar(title, subtitle = "$repo", onBack = onBack) {
            actions()
            val common = listOf(
                MenuItem("Share", Octicons.ShareAndroid16, startsGroup = menu.isNotEmpty()) { navigator.share(url) },
                MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(url) },
            )
            ActionMenu(menu + common) { open -> KebabButton(open) }
        }
        content()
    }
}
