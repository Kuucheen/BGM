package io.github.kuucheen.bettergithub.feature.discussions.create

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YamlTest {
    @Test
    fun readsNestedListsAndMappings() {
        val yaml = Yaml.parse(
            """
            # A comment
            name: Report a bug   # and another
            body:
              - type: dropdown
                attributes:
                  options:
                  - One
                  - Two: with colon
                validations:
                  required: true

              - type: input
            empty:
            last: C#
            """.trimIndent(),
        )
        assertEquals("Report a bug", yaml["name"]?.text)
        val body = yaml["body"]!!.items
        assertEquals(listOf("dropdown", "input"), body.map { it["type"]?.text })
        assertEquals("One", body[0]["attributes"]!!["options"]!!.items[0].text)
        assertEquals("with colon", body[0]["attributes"]!!["options"]!!.items[1]["Two"]?.text)
        assertTrue(body[0]["validations"]!!["required"]!!.isTrue)
        assertNull(yaml["empty"]!!.text)
        assertEquals("C#", yaml["last"]?.text)
    }

    @Test
    fun keepsLiteralBlocksAsTheyAre() {
        val yaml = Yaml.parse("a: |\n  # Not a comment\n\n    indented: yes\n  - end\n\nb: |-\n  one\nc: |+\n  two\n\nd: x")
        assertEquals("# Not a comment\n\n  indented: yes\n- end\n", yaml["a"]?.text)
        assertEquals("one", yaml["b"]?.text)
        assertEquals("two\n", yaml["c"]?.text)
        assertEquals("x", yaml["d"]?.text)
    }

    @Test
    fun foldsBlocksAndPlainText() {
        val yaml = Yaml.parse("a: >-\n  one\n  two\n\n  three\nb: first\n  second # comment\nc: >\n  text\n   more\n  end")
        assertEquals("one two\nthree", yaml["a"]?.text)
        assertEquals("first second", yaml["b"]?.text)
        assertEquals("text\n more\nend\n", yaml["c"]?.text)
    }

    @Test
    fun readsQuotedText() {
        val yaml = Yaml.parse(
            """
            a: "[Bug]: \"x\"\n\u00e9"
            b: 'it''s # fine' # comment
            "c d": "two
              lines"
            """.trimIndent(),
        )
        assertEquals("[Bug]: \"x\"\n\u00e9", yaml["a"]?.text)
        assertEquals("it's # fine", yaml["b"]?.text)
        assertEquals("two lines", yaml["c d"]?.text)
    }

    @Test
    fun readsInlineCollections() {
        val yaml = Yaml.parse("labels: ['e: wasm', bug, \"help wanted\"]\nlong: [\n  one,\n  two\n]\nmap: {a: 1, b: [x]}\nnone: []")
        assertEquals(listOf("e: wasm", "bug", "help wanted"), yaml["labels"]!!.items.map { it.text })
        assertEquals(listOf("one", "two"), yaml["long"]!!.items.map { it.text })
        assertEquals("1", yaml["map"]!!["a"]?.text)
        assertEquals(listOf("x"), yaml["map"]!!["b"]!!.items.map { it.text })
        assertEquals(emptyList(), yaml["none"]!!.items)
    }

    @Test
    fun treatsASingleValueAsAList() {
        assertEquals(listOf("bug"), Yaml.parse("labels: bug")["labels"]!!.items.map { it.text })
        assertEquals(emptyList(), Yaml.parse("labels:")["labels"]!!.items)
    }

    @Test
    fun doesNotTakeLinksForKeys() {
        val yaml = Yaml.parse("- https://github.com\n- a: https://github.com:443/x\n-\n  b: 1")
        assertEquals("https://github.com", yaml.items[0].text)
        assertEquals("https://github.com:443/x", yaml.items[1]["a"]?.text)
        assertEquals("1", yaml.items[2]["b"]?.text)
    }

    @Test
    fun reportsWhatItCannotRead() {
        assertFailsWith<YamlException> { Yaml.parse("a: \"never closed") }
        assertFailsWith<YamlException> { Yaml.parse("a: 1\n   b: 2\n c: 3") }
        assertFailsWith<YamlException> { Yaml.parse("a: 1\njust text") }
    }
}
