package io.github.kuucheen.bettergithub.feature.discussions.create

/** The questions for new discussions in a category, as repositories define them in `.github/DISCUSSION_TEMPLATE/<slug>.yml`. */
data class DiscussionForm(
    val title: String,
    val labels: List<String>,
    val elements: List<FormElement>,
) {
    val fields: List<FormElement.Field> get() = elements.filterIsInstance<FormElement.Field>()

    companion object {
        /** Reads a form. Throws [YamlException] when [yaml] isn't one. */
        fun parse(yaml: String): DiscussionForm {
            val root = Yaml.parse(yaml)
            val elements = root["body"]?.items.orEmpty().mapIndexedNotNull { index, element -> parseElement(element, index) }
            if (elements.isEmpty()) throw YamlException("The form has no fields")
            return DiscussionForm(
                title = root["title"]?.text.orEmpty(),
                labels = root["labels"].names(),
                elements = elements,
            )
        }

        /** GitHub accepts both a list and a single text with commas. */
        private fun Yaml?.names(): List<String> {
            val items = this?.items.orEmpty().mapNotNull { it.text }
            return (if (this is Yaml.Scalar) items.flatMap { it.split(',') } else items).map { it.trim() }.filter { it.isNotEmpty() }
        }

        private fun parseElement(element: Yaml, index: Int): FormElement? {
            val type = element["type"]?.text ?: throw YamlException("A field has no type")
            val attributes = element["attributes"]
            if (type == "markdown") return attributes?.get("value")?.text?.let(FormElement::Markdown)
            val input = when (type) {
                "input" -> FormInput.Line(attributes?.get("placeholder")?.text.orEmpty())
                "textarea" -> FormInput.Area(attributes?.get("placeholder")?.text.orEmpty().trimEnd(), attributes?.get("render")?.text)
                "dropdown" -> FormInput.Dropdown(
                    options = attributes?.get("options")?.items.orEmpty().mapNotNull { it.text },
                    multiple = attributes?.get("multiple")?.isTrue == true,
                )
                "checkboxes" -> FormInput.Checkboxes(
                    attributes?.get("options")?.items.orEmpty().mapNotNull { option ->
                        option["label"]?.text?.let { FormCheckbox(it.trim(), option["required"]?.isTrue == true) }
                    },
                )
                "upload" -> FormInput.Upload
                else -> throw YamlException("Unknown field type $type")
            }
            return FormElement.Field(
                id = element["id"]?.text ?: "field-$index",
                label = attributes?.get("label")?.text.orEmpty().trim(),
                description = attributes?.get("description")?.text.orEmpty().trim(),
                required = element["validations"]?.get("required")?.isTrue == true,
                initial = initialValue(input, attributes),
                input = input,
            )
        }

        private fun initialValue(input: FormInput, attributes: Yaml?): FormValue = when (input) {
            is FormInput.Line -> FormValue.Text(attributes?.get("value")?.text.orEmpty())
            is FormInput.Area -> FormValue.Text(attributes?.get("value")?.text.orEmpty().trimEnd())
            is FormInput.Dropdown -> FormValue.Choice(
                setOfNotNull(attributes?.get("default")?.text?.toIntOrNull()?.takeIf { it in input.options.indices }),
            )
            is FormInput.Checkboxes -> FormValue.Choice(emptySet())
            FormInput.Upload -> FormValue.Text("")
        }
    }
}

sealed interface FormElement {
    data class Markdown(val text: String) : FormElement

    data class Field(
        val id: String,
        val label: String,
        val description: String,
        val required: Boolean,
        val initial: FormValue,
        val input: FormInput,
    ) : FormElement
}

sealed interface FormInput {
    data class Line(val placeholder: String) : FormInput

    /** With [render], the answer is shown as code in that language. */
    data class Area(val placeholder: String, val render: String?) : FormInput

    data class Dropdown(val options: List<String>, val multiple: Boolean) : FormInput

    data class Checkboxes(val options: List<FormCheckbox>) : FormInput

    /** Files can only be uploaded on the website, so the app asks for links to them. */
    data object Upload : FormInput
}

data class FormCheckbox(val label: String, val required: Boolean)

sealed interface FormValue {
    data class Text(val text: String) : FormValue

    /** Positions of the chosen options. */
    data class Choice(val indices: Set<Int>) : FormValue
}

/** What is missing in [value], or null when it can be sent. */
fun FormElement.Field.errorFor(value: FormValue): String? = when {
    input is FormInput.Checkboxes -> "Please check all required boxes".takeIf {
        input.options.withIndex().any { (index, option) -> option.required && index !in (value as FormValue.Choice).indices }
    }
    !required || !value.isEmpty() -> null
    input is FormInput.Dropdown -> "Please select an option"
    else -> "This field is required"
}

/** Writes the answers as Markdown in the same way as github.com. */
fun DiscussionForm.toBody(values: Map<String, FormValue>): String =
    fields.joinToString("\n\n") { field -> "### ${field.label}\n\n${field.answer(values[field.id] ?: field.initial)}" }

private fun FormElement.Field.answer(value: FormValue): String {
    if (input is FormInput.Checkboxes) {
        val checked = (value as FormValue.Choice).indices
        return input.options.withIndex().joinToString("\n") { (index, option) ->
            val mark = if (index in checked) "x" else " "
            "- [$mark] ${option.label}"
        }
    }
    if (value.isEmpty()) return "_No response_"
    return when (value) {
        is FormValue.Choice -> (input as FormInput.Dropdown).options.filterIndexed { index, _ -> index in value.indices }.joinToString(", ")
        is FormValue.Text -> {
            val language = (input as? FormInput.Area)?.render
            if (language == null) value.text.trim() else "```$language\n${value.text.trimEnd()}\n```"
        }
    }
}

private fun FormValue.isEmpty(): Boolean = when (this) {
    is FormValue.Text -> text.isBlank()
    is FormValue.Choice -> indices.isEmpty()
}

/** Everything in a form that is written in Markdown. */
internal fun DiscussionForm.explanations(): List<String> = elements.flatMap { element ->
    when (element) {
        is FormElement.Markdown -> listOf(element.text)
        is FormElement.Field -> listOf(element.description) + (element.input as? FormInput.Checkboxes)?.options.orEmpty().map { it.label }
    }
}.filter { it.isNotBlank() }.distinct()
