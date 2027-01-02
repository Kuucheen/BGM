package io.github.kuucheen.bettergithub.app

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.navigation.SearchType
import kotlin.reflect.KClass
import kotlin.reflect.full.memberProperties
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SavedNavigationTest {
    @Test
    fun stacksComeBackAsTheyWere() {
        val saved = SavedNavigation(
            tab = AppTab.Explore,
            stacks = mapOf(
                AppTab.Home to listOf(Route.Home, Route.Repo(RepoId("cli", "cli")), Route.Packages("cli"), Route.Package("cli", "npm", "cli")),
                AppTab.Explore to listOf(Route.Explore, Route.Search(), Route.Search("is:curated", SearchType.Topics)),
            ),
        )
        assertEquals(saved, SavedNavigation.decode(saved.encode()))
    }

    /** Saving a route with such a property throws, which closes the app as soon as the user leaves it. */
    @Test
    fun noRouteHasAPropertyNamedLikeTheKey() {
        val conflicts = routes(Route::class).filter { route -> route.memberProperties.any { it.name == SavedNavigation.ROUTE_KEY } }
        assertEquals(emptyList(), conflicts.map { it.simpleName })
    }

    @Test
    fun unknownRoutesAreIgnored() = assertNull(SavedNavigation.decode("""{"tab":"Home","stacks":{"Home":[{"${SavedNavigation.ROUTE_KEY}":"Unknown"}]}}"""))

    private fun routes(type: KClass<out Route>): List<KClass<out Route>> =
        type.sealedSubclasses.flatMap { if (it.isSealed) routes(it) else listOf(it) }.distinct()
}
