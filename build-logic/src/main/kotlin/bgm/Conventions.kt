package bgm

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.plugins.ExtensionAware
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

const val BASE_PACKAGE = "io.github.kuucheen.bettergithub"

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.lib(alias: String) = findLibrary(alias).get()

internal fun VersionCatalog.int(alias: String) = findVersion(alias).get().requiredVersion.toInt()

/** `:core:network` becomes `io.github.kuucheen.bettergithub.core.network`. */
internal val Project.modulePackage: String
    get() = BASE_PACKAGE + path.replace(':', '.').replace("-", "")

/** Limits how many modules run tests at the same time. */
abstract class TestSlots : BuildService<BuildServiceParameters.None>

/** Tests that draw screens need much memory, so running those of every module at once would exhaust the machine. */
internal fun Project.limitTests() {
    val slots = gradle.sharedServices.registerIfAbsent("testSlots", TestSlots::class.java) { maxParallelUsages.set(4) }
    tasks.withType<Test>().configureEach {
        usesService(slots)
        maxHeapSize = "1g"
    }
}

/** Shared Kotlin module that targets Android, the JVM (tests and previews) and, on request, iOS. */
class KmpLibraryPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.multiplatform")
        pluginManager.apply("com.android.kotlin.multiplatform.library")
        pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")

        extensions.configure<KotlinMultiplatformExtension> {
            (this as ExtensionAware).extensions.configure<KotlinMultiplatformAndroidLibraryTarget>("android") {
                namespace = modulePackage
                compileSdk { version = release(libs.int("androidCompileSdk")) { minorApiLevel = libs.int("androidCompileSdkMinor") } }
                minSdk = libs.int("androidMinSdk")
                compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
            }
            jvm { compilerOptions.jvmTarget.set(JvmTarget.JVM_17) }
            if (providers.gradleProperty("bgm.enableIos").orNull.toBoolean()) {
                iosArm64()
                iosSimulatorArm64()
            }

            compilerOptions.freeCompilerArgs.addAll("-Xexpect-actual-classes")
            compilerOptions.optIn.addAll(
                "kotlin.time.ExperimentalTime",
                "kotlinx.coroutines.ExperimentalCoroutinesApi",
                "kotlinx.coroutines.FlowPreview",
            )

            sourceSets.commonMain.dependencies {
                implementation(libs.lib("coroutines-core"))
                implementation(libs.lib("serialization-json"))
                implementation(libs.lib("datetime"))
            }
            sourceSets.commonTest.dependencies {
                implementation(kotlin("test"))
                implementation(libs.lib("coroutines-test"))
                implementation(libs.lib("turbine"))
            }
        }
        tasks.withType<KotlinCompilationTask<*>>().configureEach {
            compilerOptions.progressiveMode.set(true)
        }
        limitTests()
    }
}

/** The Android app. Everything specific to it is configured in `androidApp/build.gradle.kts`. */
class AndroidApplicationPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")
        pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")
        pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
        limitTests()
    }
}

/** Adds Compose Multiplatform to a shared module. */
class KmpComposePlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply(KmpLibraryPlugin::class.java)
        pluginManager.apply("org.jetbrains.compose")
        pluginManager.apply("org.jetbrains.kotlin.plugin.compose")

        extensions.configure<KotlinMultiplatformExtension> {
            compilerOptions.optIn.addAll(
                "androidx.compose.foundation.ExperimentalFoundationApi",
                "androidx.compose.foundation.layout.ExperimentalLayoutApi",
                "androidx.compose.material3.ExperimentalMaterial3Api",
            )
            sourceSets.commonMain.dependencies {
                implementation(libs.lib("compose-runtime"))
                implementation(libs.lib("compose-foundation"))
                implementation(libs.lib("compose-animation"))
                implementation(libs.lib("compose-ui"))
                implementation(libs.lib("compose-material3"))
                implementation(libs.lib("compose-resources"))
                implementation(libs.lib("lifecycle-viewmodel"))
                implementation(libs.lib("lifecycle-runtime"))
                implementation(libs.lib("coil-compose"))
            }
        }
    }
}

/** A user facing feature: Compose UI, type safe GraphQL operations, Koin and all core modules. */
class FeaturePlugin : Plugin<Project> {
    override fun apply(target: Project) = target.applyFeature()
}

/** A feature around a conversation, such as issues. It can also use the GraphQL fragments of `:core:conversation`. */
class ConversationFeaturePlugin : Plugin<Project> {
    override fun apply(target: Project) = target.applyFeature(":core:conversation")
}

private fun Project.applyFeature(vararg fragmentModules: String) {
    pluginManager.apply(KmpComposePlugin::class.java)
    applyGraphQl(*fragmentModules)

    extensions.configure<KotlinMultiplatformExtension> {
        sourceSets.commonMain.dependencies {
            listOf("common", "network", "data", "navigation", "designsystem", "ui", "markup", "code").forEach {
                implementation(project(":core:$it"))
            }
            fragmentModules.forEach { implementation(project(it)) }
            implementation(libs.lib("koin-core"))
            implementation(libs.lib("koin-compose"))
            implementation(libs.lib("koin-compose-viewmodel"))
            implementation(libs.lib("nav3-ui"))
        }
        sourceSets.commonTest.dependencies {
            implementation(libs.lib("ktor-mock"))
        }
        sourceSets.jvmTest.dependencies {
            implementation(project(":core:testing"))
        }
    }
}
