package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.AppMark
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.AppIcon
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.feature.settings.resources.Res
import org.koin.compose.koinInject

@Composable
internal fun AboutScreen(app: AppInfo = koinInject(), settings: AppSettings = koinInject()) {
    val navigator = LocalNavigator.current
    val icon by settings.appIcon.flow.collectAsStateWithLifecycle()
    var shownAsset by remember { mutableStateOf<BundledAsset?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar("About", onBack = navigator::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            AppSummary(app, AppIcon.named(icon))
            Divider()
            SectionHeader("Font and icons")
            bundledAssets.forEach { asset ->
                ActionListItem(asset.name, description = "${asset.author} · ${asset.license}", icon = Octicons.Law16, onClick = { shownAsset = asset })
            }
            Divider()
            SectionHeader("Open source libraries")
            libraries.forEach { library ->
                ActionListItem(library.name, description = library.license, icon = Octicons.Package16, onClick = { navigator.openUrl(library.url) })
            }
        }
    }
    shownAsset?.let { LicenseSheet(it, onDismiss = { shownAsset = null }) }
}

@Composable
private fun AppSummary(app: AppInfo, icon: AppIcon) {
    val muted = PrimerTheme.colors.foreground.muted
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterHorizontally,
    ) {
        AppMark(icon, size = 72.dp)
        Text("Better GitHub Mobile", Modifier.padding(top = 12.dp), style = PrimerTheme.typography.titleLarge)
        if (app.version.isNotEmpty()) Text("Version ${app.version}", color = muted)
        Text(
            "This is an unofficial client. It is not made or endorsed by GitHub.",
            style = PrimerTheme.typography.bodySmall,
            color = muted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun LicenseSheet(asset: BundledAsset, onDismiss: () -> Unit) {
    var text by remember(asset) { mutableStateOf("") }
    LaunchedEffect(asset) { text = Res.readBytes("files/${asset.file}").decodeToString() }
    BottomSheet(onDismiss, title = asset.name) {
        Text(text, Modifier.padding(16.dp), style = PrimerTheme.typography.codeInline)
    }
}
