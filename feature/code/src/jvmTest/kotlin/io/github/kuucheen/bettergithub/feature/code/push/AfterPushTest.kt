package io.github.kuucheen.bettergithub.feature.code.push

import androidx.navigation3.runtime.NavKey
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.TestNavigator
import kotlin.test.Test
import kotlin.test.assertEquals

class AfterPushTest {
    private val repo = RepoId("cli", "cli")
    private val folder = Route.Tree(repo, "trunk", "docs")
    private val form = Route.NewPull(repo, "trunk", "octocat-patch-1")
    private val newBranch = PushResult.NewBranch("trunk", "octocat-patch-1")
    private val navigator = TestNavigator(folder)

    @Test
    fun theFormOpensOnTopOfTheFolder() {
        navigator.afterPush(repo, newBranch) { }
        assertEquals(listOf<NavKey>(folder, form), navigator.stack.toList())
    }

    @Test
    fun theFormTakesThePlaceOfTheEditor() {
        navigator.navigate(Route.EditFile(repo, "trunk", "docs/a.md"))
        navigator.afterPush(repo, newBranch, isFinished = true) { }
        assertEquals(listOf<NavKey>(folder, form), navigator.stack.toList())
    }
}
