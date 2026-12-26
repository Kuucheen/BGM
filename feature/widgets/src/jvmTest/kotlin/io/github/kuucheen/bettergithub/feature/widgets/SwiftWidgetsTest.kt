package io.github.kuucheen.bettergithub.feature.widgets

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive

/** The widgets for iOS are written in Swift, which nothing but this keeps in line with the shared code. */
class SwiftWidgetsTest {
    private val widgets = File("../../iosApp/Widgets")

    @Test
    fun everyKindIsTheSameInSwift() {
        val swift = widgets.resolve("WidgetKind.swift").readText()
        val bundle = widgets.resolve("BgmWidgets.swift").readText()
        for (kind in WidgetKind.entries) {
            val name = kind.name.replaceFirstChar(Char::lowercase)
            assertContains(swift, "case $name = \"${kind.name}\"")
            val layout = kind.layout.name.lowercase()
            val facts = "\"${kind.title}\", \"${kind.icon.fileName}\", .$layout, \"${kind.emptyText}\", \"${kind.path}\""
            assertContains(swift, "case .$name: Facts($facts)")
            assertContains(bundle, "${if (kind.needsRepository) "repositoryWidget" else "accountWidget"}(.$name, ")
        }
    }

    @Test
    fun everyIconExists() {
        val icons = widgets.resolve("Assets.xcassets/Icons").list().orEmpty().toList()
        for (icon in WidgetIcon.entries) assertContains(icons, "${icon.fileName}.imageset", "Run tools/primer")
    }

    private val WidgetIcon.fileName get() = Json.encodeToJsonElement(WidgetIcon.serializer(), this).jsonPrimitive.content
}
