package io.github.kuucheen.bettergithub.feature.code.file

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FileFormatsTest {
    @Test
    fun readsQuotedCsv() {
        val rows = parseCsv("name,note\r\n\"Doe, Jane\",\"said \"\"hi\"\"\ntwice\"\n\nx,\n", ',')
        assertEquals(listOf(listOf("name", "note"), listOf("Doe, Jane", "said \"hi\"\ntwice"), listOf("x", "")), rows)
    }

    @Test
    fun tappingLinesSelectsARange() {
        assertEquals(5..5, selectLine(null, 5))
        assertEquals(5..9, selectLine(5..5, 9))
        assertEquals(2..9, selectLine(5..9, 2))
        assertNull(selectLine(2..9, 4))
        assertEquals("L2-L9", lineLabel(2..9))
    }

    @Test
    fun followsSymlinks() {
        assertEquals("docs/a.md", resolveSymlink("src/main", "../../docs/a.md"))
        assertNull(resolveSymlink("src", "../../outside"))
        assertNull(resolveSymlink("src", "/etc/passwd"))
        assertEquals(1234, lfsSize("version https://git-lfs.github.com/spec/v1\noid sha256:abc\nsize 1234\n"))
    }

    @Test
    fun rendersNotebookTextWithOneRequest() = runTest {
        val json = """{"metadata":{"language_info":{"name":"python"}},"cells":[
            {"cell_type":"markdown","source":["# A\n","b"]},
            {"cell_type":"code","execution_count":3,"source":"1+1","outputs":[{"data":{"text/plain":["2"]}},{"traceback":["\u001b[31mboom\u001b[0m"]}]},
            {"cell_type":"markdown","source":"C"}]}"""
        var requests = 0
        val notebook = parseNotebook(json).withRenderedMarkdown { text ->
            requests++
            text.split("\n\n").joinToString("") { "<p dir=\"auto\">$it</p>" }
        }
        assertEquals(1, requests)
        assertEquals(listOf("<p dir=\"auto\"># A\nb</p>", "<p dir=\"auto\">C</p>"), notebook.cells.filterIsInstance<NotebookCell.Markdown>().map { it.html })
        assertEquals(
            NotebookCell.Code("1+1", 3, listOf(NotebookOutput.Text("2"), NotebookOutput.Text("boom"))),
            notebook.cells[1],
        )
    }

    @Test
    fun outlinesCode() {
        fun outline(name: String, code: String) = findSymbols(code, name).map { "${it.depth}${it.kind.name.first()} ${it.name}:${it.line}" }
        assertEquals(
            listOf("0T Loader:1", "1F load:2", "1V size:5", "0F <T>".replace("<T>", "use") + ":7"),
            outline("A.kt", "internal class Loader<T>(val a: Int) {\n    private suspend fun load(x: Int) {\n        val local = 1\n    }\n    val size = 2\n}\ninline fun <T> List<T>.use() = 1"),
        )
        assertEquals(listOf("0T Cmd:1", "0F Run:2", "0F main:3"), outline("a.go", "type Cmd struct {\nfunc (c *Cmd) Run() error {\nfunc main() {"))
        assertEquals(listOf("0T A:1", "1F run:2", "0F go:4"), outline("a.ts", "export class A {\n  async run(x: number): Promise<void> {\n    if (x) {\nconst go = (a: string) => a"))
        assertEquals(listOf("0H Title:1", "1H Part:5"), outline("a.md", "# Title\n```\n# no\n```\n## Part ##"))
    }

    @Test
    fun strangeLinesAreSearchedQuickly() {
        val code = listOf("*".repeat(390) + "/", "a*&".repeat(130), "# " + "a #".repeat(100_000), "(".repeat(390)).joinToString("\n")
        listOf("a.c", "a.kt", "a.java", "a.ts", "a.py", "a.go", "a.rs", "a.rb", "a.php", "a.swift", "a.sh", "a.md").forEach { findSymbols(code, it) }
        assertEquals(listOf("main"), findSymbols("static char **main(int a) {\n/****/", "a.c").map { it.name })
    }
}
