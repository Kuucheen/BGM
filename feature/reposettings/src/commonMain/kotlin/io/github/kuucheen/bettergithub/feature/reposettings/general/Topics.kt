package io.github.kuucheen.bettergithub.feature.reposettings.general

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.reposettings.MutedText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel

private const val MAX_TOPICS = 20
private const val MAX_LENGTH = 50

/** Turns what somebody typed into a valid topic: lowercase letters, numbers and hyphens. */
internal fun topicName(text: String): String =
    text.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(MAX_LENGTH)

@Serializable
private data class TopicResult(val name: String)

/** Finds existing topics while the user types. */
class TopicSearchModel(private val github: GitHubClient) : ScreenModel() {
    private val query = MutableStateFlow("")

    val suggestions: StateFlow<List<String>> = query
        .debounce(300)
        .distinctUntilChanged()
        .mapLatest { if (it.isEmpty()) emptyList() else search(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), emptyList())

    fun suggestFor(text: String) {
        query.value = topicName(text)
    }

    private suspend fun search(name: String): List<String> = try {
        github.getPage<TopicResult>("/search/topics", null, "q" to name, itemsKey = "items", perPage = 8).items.map { it.name }
    } catch (_: GitHubException) {
        // Suggestions are only a help, topics can be typed in full.
        emptyList()
    }
}

@Composable
internal fun TopicsSheet(topics: List<String>, onSave: (List<String>) -> Unit, onDismiss: () -> Unit, model: TopicSearchModel = koinViewModel()) {
    var chosen by rememberSaveable { mutableStateOf(topics) }
    var text by rememberSaveable { mutableStateOf("") }
    val found by model.suggestions.collectAsStateWithLifecycle()
    val typed = topicName(text)
    LaunchedEffect(text) { model.suggestFor(text) }

    fun add(topic: String) {
        if (topic.isNotEmpty() && topic !in chosen && chosen.size < MAX_TOPICS) chosen = chosen + topic
        text = ""
    }

    BottomSheet(onDismiss, "Topics") {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            MutedText("Add topics to categorize your repository and make it more discoverable. Up to $MAX_TOPICS.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                chosen.forEach { topic ->
                    Button(topic, { chosen = chosen - topic }, size = ButtonSize.Small, trailingIcon = Octicons.X16)
                }
            }
            TextInput(
                value = text,
                // A space or comma ends a topic, as on github.com.
                onValueChange = { if (it.endsWith(' ') || it.endsWith(',')) add(topicName(it)) else text = it },
                placeholder = "Add a topic",
                leadingIcon = Octicons.Tag16,
                enabled = chosen.size < MAX_TOPICS,
                onSubmit = { add(typed) },
            )
        }
        if (typed.isNotEmpty()) {
            (listOf(typed) + found).distinct().filter { it !in chosen }.forEach { topic ->
                ActionListItem(topic, icon = Octicons.Plus16, onClick = { add(topic) })
            }
        }
        Button(
            "Save changes",
            {
                onDismiss()
                onSave(if (typed.isEmpty()) chosen else (chosen + typed).distinct())
            },
            Modifier.fillMaxWidth().padding(16.dp),
            ButtonVariant.Primary,
        )
    }
}
