package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun EditProfileScreen(model: EditProfileModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    ShowMessages(model)
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("Public profile", onBack = navigator::back)
        LoadContent(model.profile, Modifier.weight(1f)) { profile ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
                Arrangement.spacedBy(20.dp),
            ) {
                ProfileHeader(profile)
                ProfileFields(profile, model)
            }
        }
    }
}

@Composable
private fun ProfileHeader(profile: Profile) {
    val navigator = LocalNavigator.current
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(profile.avatarUrl, null, size = 64.dp)
        Column(Modifier.weight(1f)) {
            Text(profile.login, style = PrimerTheme.typography.titleMedium)
            LinkText("Edit picture and pronouns on the website", { navigator.webUrl(Route.EditProfile)?.let(navigator::openInBrowser) })
        }
    }
}

@Composable
private fun ProfileFields(profile: Profile, model: EditProfileModel) {
    val form by model.form.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    FormField("Name", hint = "Your name may appear around GitHub where you contribute or are mentioned.") {
        TextInput(form.name, { model.edit(form.copy(name = it)) })
    }
    val length = "${form.bio.length} of ${ProfileForm.MAX_BIO_LENGTH} characters"
    FormField("Bio", hint = "$length. You can @mention other users and organizations.", error = "$length. Shorten it.".takeIf { form.bioTooLong }) {
        TextInput(form.bio, { model.edit(form.copy(bio = it)) }, isError = form.bioTooLong, minLines = 3)
    }
    FormField("Company", hint = "@mention your company's GitHub organization to link it.") {
        TextInput(form.company, { model.edit(form.copy(company = it)) }, leadingIcon = Octicons.Organization16)
    }
    FormField("Location") {
        TextInput(form.location, { model.edit(form.copy(location = it)) }, leadingIcon = Octicons.Location16)
    }
    FormField("Website") {
        TextInput(form.website, { model.edit(form.copy(website = it)) }, leadingIcon = Octicons.Link16, keyboardType = KeyboardType.Uri)
    }
    FormField("X (Twitter) username") {
        TextInput(form.twitter, { model.edit(form.copy(twitter = it)) }, leadingIcon = Octicons.Mention16, keyboardType = KeyboardType.Ascii)
    }
    CheckboxRow(
        "Available for hire",
        form.hireable,
        { model.edit(form.copy(hireable = it)) },
        description = "Lets job boards and recruiters know that you are looking for work.",
    )
    Button(
        "Update profile",
        { model.save(profile) },
        Modifier.fillMaxWidth(),
        ButtonVariant.Primary,
        ButtonSize.Large,
        enabled = !form.bioTooLong && form.changesFrom(profile.toForm()).isNotEmpty(),
        loading = running.isNotEmpty(),
    )
}
