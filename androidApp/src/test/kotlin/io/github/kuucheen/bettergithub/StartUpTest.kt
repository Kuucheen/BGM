package io.github.kuucheen.bettergithub

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import kotlin.test.AfterTest
import kotlin.test.Test
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner

/** Starts the real app with everything it consists of on a simulated device. */
@RunWith(RobolectricTestRunner::class)
class StartUpTest {
    /** Robolectric doesn't run the initializers of libraries as Android does. */
    @get:Rule(order = 0)
    val workManager = object : ExternalResource() {
        override fun before() = WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
    }

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    @AfterTest
    fun stop() = stopKoin()

    @Test
    fun showsHowToSignIn(): Unit = ActivityScenario.launch(MainActivity::class.java).use {
        compose.onNodeWithText("Better GitHub Mobile").assertIsDisplayed()
        compose.onNodeWithText("Sign in with GitHub").assertIsDisplayed()
        compose.onNodeWithText("Use a personal access token").performClick()
        compose.onNode(hasSetTextAction()).assertExists()
        it.recreate()
        compose.onNode(hasSetTextAction()).assertExists()
    }

    @Test
    fun linksWaitForTheSignIn() {
        val link = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/cli/cli"))
            .setClass(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        ActivityScenario.launch<MainActivity>(link).use {
            compose.onNodeWithText("Sign in with GitHub").assertIsDisplayed()
        }
    }
}
