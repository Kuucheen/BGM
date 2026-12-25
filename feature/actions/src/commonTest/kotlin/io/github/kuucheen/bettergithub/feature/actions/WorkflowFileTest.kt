package io.github.kuucheen.bettergithub.feature.actions

import io.github.kuucheen.bettergithub.feature.actions.dispatch.inputValues
import io.github.kuucheen.bettergithub.feature.actions.dispatch.problem
import io.github.kuucheen.bettergithub.feature.actions.workflow.DispatchInput
import io.github.kuucheen.bettergithub.feature.actions.workflow.InputType
import io.github.kuucheen.bettergithub.feature.actions.workflow.JobDefinition
import io.github.kuucheen.bettergithub.feature.actions.workflow.get
import io.github.kuucheen.bettergithub.feature.actions.workflow.parseWorkflowFile
import io.github.kuucheen.bettergithub.feature.actions.workflow.parseYaml
import io.github.kuucheen.bettergithub.feature.actions.workflow.text
import io.github.kuucheen.bettergithub.feature.actions.workflow.texts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class WorkflowFileTest {
    private val file = parseWorkflowFile(
        """
        name: Release # shown in the list
        "on":
          push:
            branches: [main, 'release/**']
          workflow_dispatch:
            inputs:
              version:
                description: "Version: like 1.2.3 # without v"
                required: true
              level:
                type: choice
                description: >-
                  How much
                  to log
                options:
                - info
                - "debug"
                default: debug
              dry_run: { type: boolean, default: true }
              count:
                type: number
                default: 3
              target:
                type: environment
        permissions: {}
        jobs:
          build:
            name: Build ${'$'}{{ matrix.os }}
            strategy:
              matrix:
                os: [ubuntu-latest, windows-latest]
            steps:
              - uses: actions/checkout@v5
              - run: |
                  echo "jobs:"
                  needs: nothing

                  exit 0
          test:
            needs: build
          deploy:
            needs: [build, test]
        """.trimIndent(),
    )

    @Test
    fun readsInputs() = assertEquals(
        listOf(
            DispatchInput("version", InputType.Text, "Version: like 1.2.3 # without v", true, "", emptyList()),
            DispatchInput("level", InputType.Choice, "How much to log", false, "debug", listOf("info", "debug")),
            DispatchInput("dry_run", InputType.Boolean, null, false, "true", emptyList()),
            DispatchInput("count", InputType.Number, null, false, "3", emptyList()),
            DispatchInput("target", InputType.Environment, null, false, "", emptyList()),
        ),
        file.inputs,
    )

    @Test
    fun readsJobs() = assertEquals(
        listOf(
            JobDefinition("build", "Build ${'$'}{{ matrix.os }}", emptyList()),
            JobDefinition("test", null, listOf("build")),
            JobDefinition("deploy", null, listOf("build", "test")),
        ),
        file.jobs,
    )

    @Test
    fun findsOutWhetherAWorkflowCanBeStarted() {
        listOf(
            "on: workflow_dispatch", "on: [push, workflow_dispatch]", "on:\n  - workflow_dispatch", "on:\n  workflow_dispatch:\n  push:",
        ).forEach {
            assertEquals(emptyList(), parseWorkflowFile(it).inputs, it)
        }
        listOf("on: push", "on:\n  push:\n    branches: [workflow_dispatch]", "", "- just\n- a list").forEach {
            assertNull(parseWorkflowFile(it).inputs, it)
        }
    }

    @Test
    fun readsBlockTextsAnchorsAndQuotes() {
        val yaml = parseYaml(
            """
            script: |
              if true; then
                echo 'a: b'
              fi
            base: &base
              list: ["a, b", 'it''s', c]
            copy: *base
            url: https://example.com/#anchor
            tab: "a\tb"
            items:
              - name: one
                value: 1
              - name: two
            """.trimIndent(),
        )
        assertEquals("if true; then\n  echo 'a: b'\nfi\n", yaml["script"].text)
        assertEquals(listOf("a, b", "it's", "c"), yaml["copy"]["list"].texts)
        assertEquals("https://example.com/#anchor", yaml["url"].text)
        assertEquals("a\tb", yaml["tab"].text)
        assertNotNull(yaml["items"])
    }

    /** Anybody can put such a file into a repository. */
    @Test
    fun survivesEndlessNesting() {
        parseYaml("a: " + "[".repeat(50_000))
        parseYaml((0 until 3_000).joinToString("\n") { " ".repeat(it) + "a:" })
        parseYaml("a: " + "&x ".repeat(50_000))
    }

    @Test
    fun checksAndCollectsValues() {
        val (version, level, _, count) = file.inputs!!
        assertEquals("This is required", problem(version, " "))
        assertEquals("This has to be a number", problem(count, "x"))
        assertNull(problem(count, "1.5"))
        assertNull(problem(level, ""))
        assertEquals(
            mapOf("version" to "2.0", "level" to "debug", "dry_run" to "false", "count" to "3"),
            inputValues(file.inputs.orEmpty(), mapOf("version" to "2.0", "dry_run" to "false")),
        )
    }
}
