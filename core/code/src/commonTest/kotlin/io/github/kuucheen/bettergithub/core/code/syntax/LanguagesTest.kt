package io.github.kuucheen.bettergithub.core.code.syntax

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LanguagesTest {
    private fun titleOf(path: String, firstLine: String = "") = Languages.ofFile(path, firstLine)?.title

    @Test
    fun findsLanguagesByFileName() {
        assertEquals("Kotlin", titleOf("src/main/Foo.kt"))
        assertEquals("Kotlin", titleOf("build.gradle.kts"))
        assertEquals("Dockerfile", titleOf("docker/Dockerfile"))
        assertEquals("Dockerfile", titleOf("Dockerfile.dev"))
        assertEquals("CMake", titleOf("CMakeLists.txt"))
        assertEquals("Ignore List", titleOf(".github/CODEOWNERS"))
        assertEquals("JSON", titleOf("config.json.example"))
        assertEquals("TSX", titleOf("App.test.tsx"))
        assertEquals("R", titleOf("analysis.R"))
        assertNull(titleOf("LICENSE"))
        assertNull(titleOf("notes.txt"))
    }

    @Test
    fun findsLanguagesByInterpreter() {
        assertEquals("Python", titleOf("bin/tool", "#!/usr/bin/env python3"))
        assertEquals("Shell", titleOf("bin/tool", "#!/bin/bash -e"))
        assertEquals("JavaScript", titleOf("bin/tool", "#!/usr/bin/env -S node --no-warnings"))
        assertEquals("XML", titleOf("layout", "<?xml version=\"1.0\"?>"))
    }

    @Test
    fun findsLanguagesByName() {
        assertEquals("C++", Languages.byName("C++")?.title)
        assertEquals("JavaScript", Languages.byName("js")?.title)
        assertEquals("Shell", Languages.byName("bash")?.title)
        assertNull(Languages.byName(""))
        assertNull(Languages.byName("unknown"))
    }
}
