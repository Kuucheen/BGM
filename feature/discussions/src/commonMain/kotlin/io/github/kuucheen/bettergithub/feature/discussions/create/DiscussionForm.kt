package io.github.kuucheen.bettergithub.feature.discussions.create

import io.github.kuucheen.bettergithub.core.conversation.form.FormElement
import io.github.kuucheen.bettergithub.core.conversation.form.Yaml
import io.github.kuucheen.bettergithub.core.conversation.form.YamlException
import io.github.kuucheen.bettergithub.core.conversation.form.names
import io.github.kuucheen.bettergithub.core.conversation.form.parseFormElements

/** The questions for new discussions in a category, as repositories define them in `.github/DISCUSSION_TEMPLATE/<slug>.yml`. */
data class DiscussionForm(val title: String, val labels: List<String>, val elements: List<FormElement>) {
    companion object {
        /** Reads a form. Throws [YamlException] when [yaml] isn't one. */
        fun parse(yaml: String): DiscussionForm {
            val root = Yaml.parse(yaml)
            return DiscussionForm(root["title"]?.text.orEmpty(), root["labels"].names(), parseFormElements(root))
        }
    }
}
