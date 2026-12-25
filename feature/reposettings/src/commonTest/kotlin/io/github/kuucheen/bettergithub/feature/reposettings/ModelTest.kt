package io.github.kuucheen.bettergithub.feature.reposettings

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** What tests of models need: a main thread and a repository. */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class ModelTest {
    protected val scheduler = StandardTestDispatcher()
    protected val repo = RepoId("octo", "hello")

    @BeforeTest
    fun setMain() = Dispatchers.setMain(scheduler)

    @AfterTest
    fun resetMain() = Dispatchers.resetMain()

    protected suspend fun <T> Loader<T>.loaded(): T = state.first { it is LoadState.Loaded && !it.refreshing }.valueOrNull!!
}

fun json(text: String): JsonElement = Json.parseToJsonElement(text)
