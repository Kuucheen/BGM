package io.github.kuucheen.bettergithub.core.code.syntax

import io.github.kuucheen.bettergithub.core.code.tokensOf
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class HighlightingTest {
    /** The colored parts of [code], such as `Keyword fun`. */
    private fun highlight(language: String, code: String): List<String> {
        val tokens = tokensOf(code, Languages.byName(language)!!.grammar)
        return List(tokens.size) { "${tokens.type(it)} ${code.substring(tokens.start(it), tokens.end(it))}" }
    }

    private fun check(language: String, code: String, vararg expected: String) {
        val actual = highlight(language, code)
        expected.forEach { assertContains(actual, it, "in $language, found $actual") }
    }

    private fun checkAll(language: String, code: String, vararg expected: String) =
        assertEquals(expected.toList(), highlight(language, code))

    @Test
    fun kotlin() {
        checkAll(
            "kotlin", "fun greet(name: String) = \"Hi \$name\" // done",
            "Keyword fun", "Entity greet", "Keyword :", "Constant String", "Keyword =", "String \"Hi ",
            "Entity \$name", "String \"", "Comment // done",
        )
        check("kotlin", "/* a /* b */ c */ val x = 1", "Comment /* a /* b */ c */", "Keyword val", "Constant 1")
        check("kotlin", "val s = \"\"\"\n\"quoted\"\n\"\"\"\nclass Foo", "String \"\"\"\n\"quoted\"\n\"\"\"", "Keyword class", "Entity Foo")
    }

    @Test
    fun jvm() {
        check("java", "@Override public int size() { return 1; }", "Constant @Override", "Keyword public", "Entity size", "Constant 1")
        check("scala", "def run(): Int = s\"\${x}\"", "Keyword def", "Entity run", "Entity Int")
        check("groovy", "implementation 'foo:bar:1'", "String 'foo:bar:1'")
    }

    @Test
    fun cFamily() {
        check("c", "#include <stdio.h>\nint main(void) { return 0; }", "Keyword #include", "String <stdio.h>", "Entity main", "Constant 0")
        check("cpp", "namespace foo { class Bar; }", "Keyword namespace", "Keyword class")
        check("csharp", "var x = \$\"{y}\"; // z", "Comment // z")
        check("go", "func main() { fmt.Println(`a\nb`) }", "Keyword func", "Entity main", "String `a\nb`")
        check("rust", "fn main() { println!(\"a\"); }", "Keyword fn", "Entity main", "String \"a\"")
        check("zig", "const std = @import(\"std\");", "Keyword const", "String \"std\"")
        check("objective-c", "@interface Foo : NSObject", "Keyword @interface")
        check("swift", "func f() -> Int { \"\\(x)\" }", "Keyword func", "Entity f")
        check("dart", "class A extends B {}", "Keyword class", "Keyword extends")
    }

    @Test
    fun web() {
        check("ts", "const f = async (a: string) => /a\\/b/g", "Keyword const", "Keyword async", "String /a\\/b/g")
        checkAll("js", "a = b / c / d", "Constant =", "Constant /", "Constant /")
        check("tsx", "return <Box size={1}>if</Box>", "Keyword return", "Constant 1")
        checkAll("html", "<a href=\"x\">for</a>", "Tag a", "Constant href", "String x", "Tag a")
        check("html", "<script>let a = 1</script><style>a { color: red }</style>", "Keyword let", "Constant 1", "Constant color")
        check("vue", "<template>{{ foo(1) }}</template>", "Constant 1", "Tag template")
        check("svelte", "{#if a}<b/>{/if}", "Keyword #if", "Tag b", "Keyword /if")
        check("xml", "<!-- a\nb --><c d='e'/>", "Comment <!-- a\nb -->", "Tag c", "String 'e'")
        check("scss", "\$a: 1px;\n.b { &:hover { color: \$a; } }", "Variable \$a", "Entity .b", "Tag &", "Constant 1", "Keyword px")
    }

    @Test
    fun data() {
        checkAll("json", """{"a": ["b", 1.5, true]}""", "Tag \"a\"", "String \"b\"", "Constant 1.5", "Constant true")
        checkAll(
            "yaml", "on: push\njobs:\n  - run: |\n      echo: 1\n      done\n    if: false # why",
            "Tag on", "String push", "Tag jobs", "Tag run", "Keyword |",
            "String \n      echo: 1\n      done", "Tag if", "Constant false", "Comment # why",
        )
        check("yaml", "a: {b: [1, 'c']}\nd: http://e", "Tag b", "Constant 1", "String 'c'", "String http://e")
        checkAll("toml", "[a.b]\nc-1 = 2024-01-01 # d", "Entity a.b", "Constant 2024-01-01", "Comment # d")
        checkAll("ini", "[a]\nb = c\n; d", "Entity a", "Keyword b", "Comment ; d")
        check("graphql", "type Foo { type: Int! }", "Keyword type", "Entity Foo", "Constant Int", "Keyword !")
        check("proto", "message Foo { string bar = 1; }", "Keyword message", "Entity Foo", "Keyword string", "Constant 1")
        check("terraform", "resource \"a\" \"b\" {\n  c = \"\${d}\"\n}", "Entity resource", "String \"a\"")
        check("sql", "SELECT count(*) FROM a -- b\nWHERE c = 'it''s'", "Keyword SELECT", "Constant count", "Comment -- b", "String 'it''s'")
    }

    @Test
    fun scripts() {
        check("python", "def f(x):\n  \"\"\"a\n  b\"\"\"\n  return None", "Keyword def", "Entity f", "Constant None")
        check("ruby", "def a?\n  :b\nend", "Keyword def", "Keyword end")
        check("php", "<b><?php echo \$a; ?></b>", "Tag b", "Keyword echo")
        check("perl", "my \$a = qw(b c);", "Keyword my")
        check("lua", "local a = [[b\nc]] -- d", "Keyword local", "String [[b\nc]]", "Comment -- d")
        check("r", "f <- function(x) x", "Keyword function")
        check("julia", "function f(x) end", "Keyword function", "Entity f", "Keyword end")
    }

    @Test
    fun shells() {
        checkAll(
            "bash", "if [ -f \"\$a\" ]; then echo done; fi # b",
            "Keyword if", "Constant [", "String \"", "String \"", "Keyword then", "Constant echo", "Keyword fi", "Comment # b",
        )
        check("bash", "cat <<EOF\nif \$a\nEOF\nexit 1", "Keyword <<EOF", "String if ", "Keyword EOF", "Constant exit")
        check(
            "powershell", "Get-Item -Path 'a' | Where-Object { \$_ -eq \$null }",
            "Constant Get-Item", "String 'a'", "Keyword -eq", "Constant \$null",
        )
        checkAll("dockerfile", "FROM a AS b\nRUN c \\\n  FROM # d", "Keyword FROM", "Keyword AS", "Keyword RUN")
        check("makefile", "all: a\n\techo \$(B)\nC := d", "Entity all", "Constant echo", "Keyword :=")
        check("cmake", "if(A)\n  message(\"b\")\nendif()", "Keyword if", "Constant message", "String \"b\"", "Keyword endif")
        check("vim", "\" a\nlet b = \"c\"", "Comment \" a", "Keyword let", "String \"c\"")
    }

    @Test
    fun functional() {
        check("clojure", "(defn f [x] (inc :a)) ; b", "Keyword defn", "Entity f", "Entity inc", "Constant :a", "Comment ; b")
        check("elixir", "def f(a), do: :b", "Keyword def", "Entity f", "Constant :b")
        check("erlang", "-module(a).\nf() -> ok. % b", "Keyword -module", "Entity f", "Constant ok", "Comment % b")
        check("haskell", "f :: Int\nf = 'a' {- b -}", "Entity f", "Constant Int", "String 'a'", "Comment {- b -}")
        check("ocaml", "let f x = (* a *) x", "Keyword let", "Entity f", "Comment (* a *)")
        check("fsharp", "let f x = x // a", "Keyword let", "Entity f", "Comment // a")
        check("nix", "{ a.b = ''\${c}''; }", "Variable a.b")
    }

    @Test
    fun text() {
        check(
            "markdown", "# A\n- **b** `c` [d](e)\n```js\nlet f\n```\n",
            "Heading # A", "ListMarker -", "Bold **b**", "Constant `c`", "Link e", "Keyword let", "String ```",
        )
        check("latex", "\\section{A} % b", "Keyword \\section", "Heading A", "Comment % b")
        checkAll("diff", "@@ -1 +1 @@\n-a\n+b\n c", "DiffRange @@ -1 +1 @@", "Deleted -a", "Inserted +b")
    }

    /** Every language has to cope with every text: tokens stay in order and inside of the text, and nothing takes forever. */
    @Test
    fun survivesOddInput() {
        val mixed = "ab(\"'\\/*<{[`$#@%\n\t :-=>|"
        val inputs = listOf(
            "", "\n", "\"", "'", "\\", "/*", "<!--", "<a b=\"", "\${", "\"\${\"\${", "`", "<<EOF", "<<EOF\n",
            "{{", "---", "a: |", "[", "```", "'''", "$",
            "#", "@", "((((", "))))", "\"\\", "$(", "%q(", "~r/", "<script>", "<style>", "<?php",
            "@@", "&", "\uD83D", "a:\n  - |\n", "R\"(", "r#\"", "[=[",
        ) + List(60) { seed -> CharArray(200) { mixed[(it * it * 7 + it * seed * 13 + seed) % mixed.length] }.concatToString() }
        Languages.all.forEach { language ->
            inputs.forEach { input ->
                val tokens = tokensOf(input, language.grammar)
                var last = 0
                repeat(tokens.size) {
                    assertTrue(tokens.start(it) >= last && tokens.end(it) in tokens.start(it)..input.length, "${language.title}: $input")
                    last = tokens.end(it)
                }
            }
        }
    }

    @Test
    fun isFastEnoughForLargeAndMinifiedFiles() {
        val minified = "function a(b){return b?c(\"d\",{e:1/2}):f.g(/h/)}".repeat(20_000)
        val long = "    val foo = bar(\"baz \$qux\") // comment\n".repeat(50_000)
        val json = "{\"a\":[1,2]},".repeat(100_000)
        val yaml = "- a: b\n".repeat(100_000)
        listOf("js" to minified, "kotlin" to long, "json" to json, "yaml" to yaml).forEach { (language, code) ->
            val duration = measureTime { tokensOf(code, Languages.byName(language)!!.grammar) }
            assertTrue(duration < 5.seconds, "$language took $duration")
        }
    }
}
