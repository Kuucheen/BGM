package io.github.kuucheen.bettergithub.core.code

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.isApiProxyRunning
import io.github.kuucheen.bettergithub.core.testing.screenTest
import io.github.kuucheen.bettergithub.core.ui.Feature
import java.net.URI
import kotlin.test.Test
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import org.koin.dsl.module
import org.koin.mp.KoinPlatform

class CodeScreensLiveTest {
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        namingStrategy = JsonNamingStrategy.SnakeCase
    }

    private fun load(path: String, type: String = "application/vnd.github+json"): String =
        URI("http://127.0.0.1:8787/$path").toURL().openConnection().apply { setRequestProperty("Accept", type) }
            .getInputStream().use { it.readBytes().decodeToString() }

    private fun file(path: String) = load(path, "application/vnd.github.raw+json")

    private fun files(path: String) = json.decodeFromString<List<DiffFileResponse>>(load(path)).map { it.toDiffFile() }

    /** Takes a picture of [content], which is skipped if there is no proxy to get real data from. */
    private fun show(
        name: String,
        theme: PrimerThemeName = PrimerThemeName.Dark,
        widthDp: Int = 411,
        test: ScreenTestScope.() -> Unit = { },
        content: () -> @Composable () -> Unit,
    ) {
        if (!isApiProxyRunning()) return
        val screen = content()
        screenTest(Route.Explore, Feature(module { }) { entry<Route.Explore> { screen() } }, theme = theme, widthDp = widthDp) {
            waitForContent()
            test()
            screenshot(name)
        }
    }

    @Test
    fun goFile() = show("code-go") {
        val code = file("repos/cli/cli/contents/pkg/cmd/issue/list/list.go?ref=v2.60.0")
        val match = findInCode(code, "issue")[30];
        { CodeView(code, "list.go", Modifier.fillMaxSize(), onLineClick = { }, searchQuery = "issue", currentMatch = match) }
    }

    @Test
    fun kotlinFile() = show("code-kotlin", PrimerThemeName.Light) {
        val code = file("repos/square/okio/contents/okio/src/commonMain/kotlin/okio/ByteString.kt?ref=parent-3.9.0");
        { CodeView(code, "ByteString.kt", Modifier.fillMaxSize(), selectedLines = 70..73) }
    }

    @Test
    fun blocks() = show("code-blocks", PrimerThemeName.Light) {
        val workflow = file("repos/cli/cli/contents/.github/workflows/go.yml?ref=v2.60.0").lines().take(22).joinToString("\n")
        val shell = file("repos/cli/cli/contents/script/release?ref=v2.60.0").lines().drop(30).take(24).joinToString("\n");
        {
            Column(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp)) {
                BorderBox { CodeBlock(workflow, "yaml", Modifier.fillMaxWidth()) }
                BorderBox { CodeBlock(shell, "sh", Modifier.fillMaxWidth()) }
                DiffSummary(files = 12, additions = 1204, deletions = 1)
            }
        }
    }

    @Composable
    private fun Diff(files: List<DiffFile>, annotated: Set<Pair<DiffSide, Int>> = emptySet(), split: Boolean = false) {
        LazyColumn(Modifier.fillMaxSize()) {
            files.forEachIndexed { index, file ->
                val options = DiffFileOptions(
                    collapsed = index == 1,
                    onToggleCollapsed = { },
                    viewed = index == 1,
                    onViewedChange = { },
                    onOpenFile = { },
                    onComment = { _, _, _ -> },
                    annotatedLines = if (index == 0) annotated else emptySet(),
                    annotation = { side, line ->
                        BorderBox(Modifier.padding(8.dp)) {
                            Text("Comment on $side $line", Modifier.padding(12.dp), style = PrimerTheme.typography.bodyMedium)
                        }
                    },
                    split = split,
                )
                diffFile(file, options)
            }
        }
    }

    @Test
    fun goDiff() = show("diff-go") {
        val files = files("repos/cli/cli/pulls/15406/files");
        { Diff(files, files[0].state.lines.mapNotNull { it.newLine }.drop(8).take(1).map { DiffSide.Right to it }.toSet()) }
    }

    @Test
    fun reactDiff() = show("diff-react", PrimerThemeName.Light) {
        val files = files("repos/primer/react/pulls/9202/files?per_page=60").sortedBy { it.change != FileChange.Renamed };
        { Diff(files) }
    }

    @Test
    fun wrappedDiff() = show(
        "diff-wrapped",
        test = {
            KoinPlatform.getKoin().get<AppSettings>().codeWrapLines.value = true
            waitForContent()
        },
    ) {
        val files = files("repos/primer/react/pulls/9174/files").asReversed();
        { Diff(files) }
    }

    @Test
    fun filesWithoutLines() = show("diff-without-lines", PrimerThemeName.Light) {
        val files = listOf(
            DiffFile("dist/a.min.js", null, FileChange.Deleted, 0, 1, "@@ -1 +0,0 @@\n-${"var a = 1;".repeat(400)}\n\\ No newline at end of file"),
            DiffFile("assets/header.png", null, FileChange.Added, 0, 0, null),
            DiffFile("assets/logo.png", null, FileChange.Added, 0, 0, null),
            DiffFile("documentation/new/name.md", "documentation/old/name.md", FileChange.Renamed, 0, 0, null),
            DiffFile("pnpm-lock.yaml", null, FileChange.Modified, 21_402, 18_000, null),
        );
        { Diff(files) }
    }

    @Test
    fun splitDiff() = show("diff-split", widthDp = 900) {
        val files = files("repos/primer/react/pulls/9174/files");
        { Diff(files, split = true) }
    }
}
