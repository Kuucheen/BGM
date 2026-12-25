package io.github.kuucheen.bettergithub.feature.issues.create

import io.github.kuucheen.bettergithub.core.conversation.form.FormElement
import io.github.kuucheen.bettergithub.core.conversation.form.Yaml
import io.github.kuucheen.bettergithub.core.conversation.form.YamlException
import io.github.kuucheen.bettergithub.core.conversation.form.names
import io.github.kuucheen.bettergithub.core.conversation.form.parseFormElements

/** An issue form, as repositories define them in `.github/ISSUE_TEMPLATE/<name>.yml`. */
data class IssueForm(
    val name: String,
    val description: String,
    val title: String,
    val labels: List<String>,
    val assignees: List<String>,
    val type: String?,
    val elements: List<FormElement>,
) {
    companion object {
        /** Reads a form. Throws [YamlException] when [yaml] isn't one. */
        fun parse(yaml: String): IssueForm {
            val root = Yaml.parse(yaml)
            return IssueForm(
                elements = parseFormElements(root),
                name = root["name"]?.text ?: throw YamlException("The form has no name"),
                description = root["description"]?.text.orEmpty().trim(),
                title = root["title"]?.text.orEmpty(),
                labels = root["labels"].names(),
                assignees = root["assignees"].names(),
                type = root["type"]?.text,
            )
        }
    }
}
