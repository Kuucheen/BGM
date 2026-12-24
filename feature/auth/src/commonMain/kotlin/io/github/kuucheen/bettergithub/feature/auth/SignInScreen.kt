package io.github.kuucheen.bettergithub.feature.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import org.koin.compose.viewmodel.koinViewModel

/** The start screen of the app, and with [addAccount] the way to add another account. */
@Composable
internal fun SignInScreen(addAccount: Boolean, model: SignInModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.finished) { if (state.finished) navigator.back() }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = state.step != SignInStep.Start,
        onBackCompleted = model::back,
    )
    AnimatedContent(
        targetState = state,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        contentKey = { it.step::class },
    ) { current ->
        when (val step = current.step) {
            SignInStep.Start -> StartStep(current, model, onBack = navigator::back.takeIf { addAccount })
            SignInStep.Server -> ServerStep(current, model)
            SignInStep.Token -> TokenStep(current, model)
            is SignInStep.Device -> DeviceStep(step, current, model)
            is SignInStep.Review -> ReviewStep(step.owner, current, model)
        }
    }
}

/** A page of the sign-in with a bar at the top. [content] scrolls and stays readable on wide screens. */
@Composable
internal fun StepPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(title, onBack = onBack)
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Alignment.TopCenter) {
            Column(
                modifier = Modifier.navigationBarsPadding().widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                content = content,
            )
        }
    }
}
