package io.github.kuucheen.bettergithub.feature.actions.workflow

import androidx.compose.material3.Text

enum class InputType { Text, Number, Boolean, Choice, Environment }

/** A value that a workflow asks for when somebody starts it. */
data class DispatchInput(
    val name: String,
    val type: InputType,
    val description: String?,
    val required: Boolean,
    val default: String,
    val options: List<String>,
)

/** A job as it is written in the workflow file. It can lead to any number of jobs in a run. */
data class JobDefinition(val key: String, val name: String?, val needs: List<String>)

/** What the app needs to know from a workflow file. [inputs] is null when the workflow can't be started by hand. */
data class WorkflowFile(val inputs: List<DispatchInput>?, val jobs: List<JobDefinition>)

fun parseWorkflowFile(text: String): WorkflowFile {
    val yaml = parseYaml(text)
    val jobs = (yaml["jobs"] as? Yaml.Mapping)?.entries.orEmpty().map { (key, job) ->
        JobDefinition(key, job["name"].text, job["needs"].texts)
    }
    return WorkflowFile(dispatchInputs(yaml["on"]), jobs)
}

private const val DISPATCH = "workflow_dispatch"

private fun dispatchInputs(triggers: Yaml?): List<DispatchInput>? {
    // `on` can be one event, a list of events, or a mapping with details for each.
    if (triggers !is Yaml.Mapping) return if (DISPATCH in triggers.texts) emptyList() else null
    val dispatch = triggers[DISPATCH] ?: return null
    return (dispatch["inputs"] as? Yaml.Mapping)?.entries.orEmpty().map { (name, input) -> dispatchInput(name, input) }
}

private fun dispatchInput(name: String, input: Yaml): DispatchInput {
    val type = when (input["type"].text) {
        "boolean" -> InputType.Boolean
        "choice" -> InputType.Choice
        "number" -> InputType.Number
        "environment" -> InputType.Environment
        else -> InputType.Text
    }
    val options = input["options"].texts
    val default = input["default"].text ?: when (type) {
        InputType.Boolean -> "false"
        InputType.Choice -> options.firstOrNull().orEmpty()
        else -> ""
    }
    return DispatchInput(name, type, input["description"].text?.trim(), input["required"].text == "true", default, options)
}
