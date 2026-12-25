package io.github.kuucheen.bettergithub.feature.reposettings.integrations

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.feature.reposettings.CardsPlaceholder
import io.github.kuucheen.bettergithub.feature.reposettings.PromptDialog
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsCard
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsColumn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsModel
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import io.github.kuucheen.bettergithub.feature.reposettings.ValueRow
import io.github.kuucheen.bettergithub.feature.reposettings.optional
import io.github.kuucheen.bettergithub.feature.reposettings.rules.strings
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Serializable
data class PropertyValue(val propertyName: String, val value: JsonElement? = null)

@Serializable
data class PropertyDefinition(
    val propertyName: String,
    val valueType: String,
    val required: Boolean = false,
    val description: String? = null,
    val allowedValues: List<String>? = null,
    val valuesEditableBy: String? = null,
) {
    val isMulti: Boolean get() = valueType == "multi_select"

    /** What can be chosen, or null if any text is fine. */
    val options: List<String>? get() = if (valueType == "true_false") listOf("true", "false") else allowedValues

    /** Properties accept a list only if they can have several values, and null to go back to the default. */
    fun toJson(values: List<String>): JsonElement = when {
        values.isEmpty() -> JsonNull
        isMulti -> JsonArray(values.map(::JsonPrimitive))
        else -> JsonPrimitive(values.first())
    }
}

/** [definition] is null if the user may not see how the organization defined the property. */
data class Property(val name: String, val values: List<String>, val definition: PropertyDefinition?) {
    val canEdit: Boolean get() = definition?.valuesEditableBy == "org_and_repo_actors"
}

/** Properties without a value are only known from their definition. */
internal fun mergeProperties(values: List<PropertyValue>, definitions: List<PropertyDefinition>): List<Property> {
    val valueOf = values.associate { it.propertyName to it.value.asTexts() }
    return (definitions.map { it.propertyName } + valueOf.keys).distinct()
        .map { name -> Property(name, valueOf[name].orEmpty(), definitions.firstOrNull { it.propertyName == name }) }
}

private fun JsonElement?.asTexts(): List<String> = if (this is JsonPrimitive) listOfNotNull(contentOrNull) else strings()

class CustomPropertiesModel(repo: RepoId, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo/properties/values"

    val properties: Loader<List<Property>> = freshLoader {
        coroutineScope {
            val definitions = async { optional { github.get<List<PropertyDefinition>>("/orgs/${repo.owner}/properties/schema") } }
            mergeProperties(github.get(path), definitions.await().orEmpty())
        }
    }

    fun setValues(property: Property, values: List<String>) {
        val definition = property.definition ?: return
        properties.change(
            "property:${property.name}", property.values, values,
            { new -> map { if (it.name == property.name) it.copy(values = new) else it } },
        ) {
            github.patch<Unit>(
                path, jsonBody("properties" to listOf(jsonBody("property_name" to property.name, "value" to definition.toJson(values)))),
            )
        }
    }
}

@Composable
fun CustomPropertiesScreen(repo: RepoId, model: CustomPropertiesModel = koinViewModel { parametersOf(repo) }) {
    var editing by remember { mutableStateOf<Property?>(null) }
    SettingsPage("Custom properties", repo, SettingsSection.Properties.path, model) {
        LoadContent(model.properties, placeholder = { CardsPlaceholder() }) { properties ->
            if (properties.isEmpty()) {
                Blankslate(
                    "No custom properties",
                    description = "Organizations can define properties that describe their repositories. ${repo.owner} has none for " +
                        "this one.",
                    icon = Octicons.Note24,
                )
            } else {
                SettingsColumn {
                    if (properties.none { it.canEdit }) Banner("Only the organization can change these properties.")
                    SettingsCard(
                        "Custom properties",
                        "Decorate your repository with information such as compliance frameworks, data sensitivity, or project details.",
                    ) {
                        properties.forEach { property ->
                            row {
                                val edit = { editing = property }
                                ValueRow(
                                    property.name, property.values.joinToString().ifEmpty { null }, edit.takeIf { property.canEdit },
                                    property.definition?.description?.ifBlank { null },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    editing?.let { property -> PropertyEditor(property, { model.setValues(property, it) }) { editing = null } }
}

@Composable
private fun PropertyEditor(property: Property, onChange: (List<String>) -> Unit, onDismiss: () -> Unit) {
    val definition = property.definition ?: return
    val options = definition.options
    if (options == null) {
        PromptDialog(
            property.name, "Value", "Save", { onChange(listOfNotNull(it.ifEmpty { null })) }, onDismiss,
            property.values.firstOrNull().orEmpty(),
            hint = definition.description, allowEmpty = !definition.required,
        )
    } else {
        SelectPanel(
            title = property.name,
            items = options,
            selected = property.values.toSet(),
            onApply = { onChange(it.toList()) },
            onDismiss = onDismiss,
            searchText = { it },
            multiSelect = definition.isMulti,
        ) { Text(it) }
    }
}
