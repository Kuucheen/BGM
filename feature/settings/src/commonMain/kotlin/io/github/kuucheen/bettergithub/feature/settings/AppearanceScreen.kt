package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.data.ColorMode
import io.github.kuucheen.bettergithub.core.data.Preference
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import org.koin.compose.koinInject

@Composable
internal fun AppearanceScreen(settings: AppSettings = koinInject()) {
    val navigator = LocalNavigator.current
    val mode by settings.colorMode.flow.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        TopBar("Appearance", onBack = navigator::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                Text("Theme mode", style = PrimerTheme.typography.titleSmall)
                SegmentedControl(listOf("System", "Light", "Dark"), mode.ordinal, { settings.colorMode.value = ColorMode.entries[it] })
                Text(
                    when (mode) {
                        ColorMode.System -> "The app switches between your light and dark theme together with your device."
                        else -> "The app always uses your ${mode.title.lowercase()} theme."
                    },
                    style = PrimerTheme.typography.bodySmall,
                    color = PrimerTheme.colors.foreground.muted,
                )
            }
            Divider()
            ThemePicker(isDark = false, settings.lightTheme, settings)
            Divider()
            ThemePicker(isDark = true, settings.darkTheme, settings)
            Divider()
            PreferenceSwitch(settings.increaseContrast, "Increase contrast", "Uses stronger colors and borders in every theme.")
        }
    }
}

@Composable
private fun ThemePicker(isDark: Boolean, preference: Preference<String>, settings: AppSettings) {
    val chosen by preference.flow.collectAsStateWithLifecycle()
    val increaseContrast by settings.increaseContrast.flow.collectAsStateWithLifecycle()
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Octicon(if (isDark) Octicons.Moon16 else Octicons.Sun16, null, tint = PrimerTheme.colors.foreground.muted)
            Text(if (isDark) "Dark theme" else "Light theme", style = PrimerTheme.typography.titleSmall)
            if (PrimerTheme.colors.isDark == isDark) Label("Active", variant = LabelVariant.Accent)
        }
        PrimerThemeName.entries.filter { it.isDark == isDark }.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                pair.forEach { theme ->
                    ThemeOption(theme, increaseContrast, theme.name == chosen, { preference.value = theme.name }, Modifier.weight(1f))
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
