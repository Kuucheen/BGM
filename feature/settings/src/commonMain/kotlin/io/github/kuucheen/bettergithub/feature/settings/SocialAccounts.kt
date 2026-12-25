package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel

/** A link on the profile. [provider] is a site GitHub recognized, such as `linkedin`, or `generic`. */
@Serializable
internal data class SocialAccount(val provider: String, val url: String)

internal class SocialAccountsModel(private val github: GitHubClient) : ScreenModel() {
    val accounts: Loader<List<SocialAccount>> = loader { github.cachedGet<List<SocialAccount>>(PATH) }

    /** Calls [onAdded] when GitHub accepted the address, so that it isn't lost otherwise. */
    fun add(address: String, onAdded: () -> Unit) = action(ADD) {
        val added = github.post<List<SocialAccount>>(PATH, jsonBody("account_urls" to listOf(address)))
        accounts.update { old -> (old + added).distinctBy { it.url } }
        onAdded()
    }

    fun remove(account: SocialAccount) {
        accounts.update { it - account }
        action("remove:${account.url}", onError = { accounts.update { it + account } }) {
            github.delete(PATH, jsonBody("account_urls" to listOf(account.url)))
        }
    }

    companion object {
        const val ADD = "add"
        private const val PATH = "/user/social_accounts"
    }
}

/** The complete address for what the user typed, or null if it can't be one. */
internal fun profileAddress(text: String): String? {
    val trimmed = text.trim()
    val address = if ("://" in trimmed) trimmed else "https://$trimmed"
    return address.takeIf { Regex("""https?://[^\s/]+\.[^\s/]+(/\S*)?""").matches(it) }
}

@Composable
internal fun SocialAccountsScreen(model: SocialAccountsModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    val running by model.running.collectAsStateWithLifecycle()
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar("Social accounts", onBack = navigator::back)
        LoadContent(model.accounts, Modifier.weight(1f)) { accounts ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
                if (accounts.isEmpty()) Blankslate("No social accounts yet", description = "They are shown on your public profile.", icon = Octicons.Link24)
                accounts.forEach { account ->
                    ActionListItem(
                        text = account.url.substringAfter("://").removePrefix("www.").trimEnd('/'),
                        description = account.provider.takeIf { it != "generic" }?.replaceFirstChar(Char::uppercase),
                        icon = Octicons.Link16,
                        onClick = { navigator.openUrl(account.url) },
                        trailing = { IconButton(Octicons.Trash16, "Remove ${account.url}", { model.remove(account) }, iconSize = 16.dp) },
                    )
                    Divider()
                }
                AddAccount(busy = SocialAccountsModel.ADD in running, onAdd = model::add)
            }
        }
    }
}

@Composable
private fun AddAccount(busy: Boolean, onAdd: (address: String, onAdded: () -> Unit) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val address = profileAddress(text)
    val submit: () -> Unit = { if (address != null) onAdd(address) { text = "" } }
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
        FormField("Link to social profile") {
            TextInput(text, { text = it }, placeholder = "https://mastodon.social/@name", keyboardType = KeyboardType.Uri, onSubmit = submit)
        }
        Button("Add", submit, enabled = address != null, loading = busy)
    }
}
