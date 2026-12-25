package io.github.kuucheen.bettergithub.feature.actions.details

import androidx.compose.runtime.getValue
import io.github.kuucheen.bettergithub.feature.actions.api.Job
import io.github.kuucheen.bettergithub.feature.actions.api.RunState
import io.github.kuucheen.bettergithub.feature.actions.workflow.JobDefinition
import kotlinx.serialization.json.add

/** One job of the workflow file with the jobs it led to. [stage] counts how many others have to finish one after another before it. */
data class GraphNode(val key: String, val title: String, val jobs: List<Job>, val stage: Int, val needs: List<String>) {
    /** Jobs only show up in the API when it is their turn. */
    val state: RunState get() = if (jobs.isEmpty()) RunState.Pending else RunState.combine(jobs.map { it.state })
}

/**
 * Finds out how the [jobs] of a run depend on each other. Returns null when nothing depends on anything, or when the names
 * don't fit to the [definitions], so that a graph would be wrong.
 */
fun buildJobGraph(definitions: List<JobDefinition>, jobs: List<Job>, isActive: Boolean): List<GraphNode>? {
    val byKey = definitions.associateBy { it.key }
    val patterns = definitions.map { NamePattern(it) }
    val assigned = jobs.groupBy { job ->
        patterns.filter { it.matches(job.name) }.maxByOrNull { it.precision }?.key ?: return null
    }
    val shown = definitions.filter { isActive || it.key in assigned }.map { it.key }.toSet()
    val stages = mutableMapOf<String, Int>()

    /** [path] protects against jobs that wait for each other. */
    fun stage(key: String, path: Set<String> = emptySet()): Int = stages.getOrPut(key) {
        byKey.getValue(key).needs.filter { it in shown && it !in path }.maxOfOrNull { stage(it, path + key) + 1 } ?: 0
    }

    fun ancestors(key: String): Set<String> {
        val found = mutableSetOf<String>()
        val open = ArrayDeque(byKey.getValue(key).needs)
        while (open.isNotEmpty()) {
            val next = open.removeFirst()
            if (next in byKey && found.add(next)) open += byKey.getValue(next).needs
        }
        return found
    }
    if (shown.none { stage(it) > 0 }) return null
    return definitions.filter { it.key in shown }.map { definition ->
        val needs = definition.needs.filter { it in shown }
        // A job that needs both a and b, where b needs a, only has to be connected to b.
        val direct = needs.filter { need -> needs.none { it != need && need in ancestors(it) } }
        val own = assigned[definition.key].orEmpty()
        GraphNode(definition.key, own.singleOrNull()?.name ?: definition.title(), own, stage(definition.key), direct)
    }
}

private fun JobDefinition.title(): String = name?.takeUnless { EXPRESSION.containsMatchIn(it) } ?: key

private val EXPRESSION = Regex("""\$\{\{.*?\}\}""")

/** Recognizes the jobs of a definition: `test`, `test (ubuntu, 22)` and `test / called`, with any text in place of expressions. */
private class NamePattern(definition: JobDefinition) {
    val key = definition.key
    private val literals = (definition.name ?: definition.key).split(EXPRESSION)
    private val regex = Regex(literals.joinToString(".*") { Regex.escape(it) } + """( \(.*\))?( / .*)?""")
    val precision = literals.sumOf { it.length }

    fun matches(name: String): Boolean = regex.matches(name)
}
