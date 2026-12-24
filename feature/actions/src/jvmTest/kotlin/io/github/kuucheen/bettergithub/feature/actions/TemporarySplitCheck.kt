package io.github.kuucheen.bettergithub.feature.actions

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.feature.actions.api.Job
import io.github.kuucheen.bettergithub.feature.actions.log.LogText
import io.github.kuucheen.bettergithub.feature.actions.log.splitIntoSteps
import java.io.File
import kotlin.test.Test

class TemporarySplitCheck {
    @Test
    fun compare() {
        val dir = File("/tmp/claude-1000/-home-kuchen--t3-scratch-2026-12-24-i-want-to-have-a-28d22021/edaedb45-d23c-4f8b-86b0-57b7a09f78e0/scratchpad/actions/steps")
        val out = StringBuilder()
        dir.listFiles()!!.filter { it.name.endsWith(".json") }.forEach { file ->
            val job = GitHubClient.json.decodeFromString<Job>(file.readText())
            val sections = splitIntoSteps(LogText.parse(File(dir, file.nameWithoutExtension + ".log").readBytes()), job.steps)
            var bad = 0
            job.steps.forEach { step ->
                val real = File(dir, "${file.nameWithoutExtension}.${step.number}.log")
                val expected = if (real.readText().startsWith("{\"message")) 0 else LogText.parse(real.readBytes()).lineCount
                val actual = sections[step.number]?.lineCount ?: 0
                if (expected != actual) { bad++; out.appendLine("${file.name} step ${step.number} ${step.name} expected $expected but $actual") }
            }
            out.appendLine("${file.name}: ${job.steps.size} steps, $bad differ")
        }
        File(dir, "result.txt").writeText(out.toString())
    }
}
