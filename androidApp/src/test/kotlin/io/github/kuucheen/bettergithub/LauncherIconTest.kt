package io.github.kuucheen.bettergithub

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Looper
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.designsystem.generated.AppIcon
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class LauncherIconTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @BeforeTest
    fun start() = WorkManagerTestInitHelper.initializeTestWorkManager(context)

    @AfterTest
    fun stop() = stopKoin()

    @Test
    fun everyIconIsInTheManifest() {
        assertEquals(AppIcon.entries.map { it.name }.toSet(), launcherEntries(PackageManager.MATCH_DISABLED_COMPONENTS).toSet())
        assertEquals(listOf(AppIcon.Default.name), launcherEntries())
    }

    @Test
    fun changesWhenTheAppIsLeft() {
        val chosen = GlobalContext.get().get<AppSettings>().appIcon
        for (icon in listOf(AppIcon.Indigo, AppIcon.White, AppIcon.Default)) {
            val before = launcherEntries()
            ActivityScenario.launch(MainActivity::class.java).use {
                chosen.value = icon.name
                it.recreate()
                assertEquals(before, launcherEntries())
            }
            assertEquals(listOf(icon.name), launcherEntries())
            assertEquals(icon, LauncherIcon.current(context))
        }
    }

    @Test
    fun staysOpenWhenTheIconChanges() {
        val flags = context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0).flags
        assertNotEquals(0, flags and ActivityInfo.FLAG_RELINQUISH_TASK_IDENTITY)
        ActivityScenario.launch(MainActivity::class.java).use {
            it.onActivity { activity ->
                assertNull(shadowOf(activity).nextStartedActivity)
                GlobalContext.get().get<AppSettings>().appIcon.value = AppIcon.Indigo.name
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals(ComponentName(activity, MainActivity::class.java), shadowOf(activity).nextStartedActivity?.component)
            }
        }
    }

    private fun launcherEntries(flags: Int = 0): List<String> {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName)
        return context.packageManager.queryIntentActivities(launcher, flags).map { it.activityInfo.name.substringAfterLast('.') }
    }
}
