package io.github.kuucheen.bettergithub.core.markup.web

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What `page.js` tells the app. */
@Serializable
internal class PageMessage(
    val type: String,
    val height: Float = 0f,
    val top: Float = 0f,
    val url: String = "",
    val alt: String = "",
    val text: String = "",
) {
    fun sendTo(events: PageEvents) {
        when (type) {
            "height" -> events.onHeight(height)
            "place" -> events.onPlace(top)
            "open" -> events.onOpen(url)
            "image" -> events.onImage(url, alt)
            "copy" -> events.onCopy(text)
        }
    }

    companion object {
        fun parse(json: String): PageMessage = Json.decodeFromString(json)
    }
}

/** Browsers can't tell on their own that something is an SVG, unlike other kinds of images. */
internal fun isSvg(address: String): Boolean = address.substringBefore('?').substringBefore('#').endsWith(".svg", ignoreCase = true)
