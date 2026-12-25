package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.ActorFields
import kotlin.time.Instant

/** Puts a sentence together, see [eventText]. */
class EventTextBuilder internal constructor() {
    private val parts = mutableListOf<EventText>()

    fun text(text: String) = add(EventText.Plain(text))
    fun strong(text: String) = add(EventText.Strong(text))
    fun struck(text: String) = add(EventText.Struck(text))
    fun actor(actor: ActorUi) = add(EventText.Actor(actor))
    fun label(name: String, color: String) = add(EventText.Label(name, color))
    fun code(text: String, url: String?) = add(EventText.Code(text, url))
    fun branch(name: String) = add(EventText.Branch(name))
    fun link(text: String, url: String) = add(EventText.Link(text, url))

    /** Adds all [items] as "a, b and c". */
    fun <T> list(items: List<T>, add: EventTextBuilder.(T) -> Unit) = items.forEachIndexed { index, item ->
        if (index > 0) text(if (index == items.lastIndex) " and " else ", ")
        add(item)
    }

    internal fun build(): List<EventText> = parts.toList()

    private fun add(part: EventText) {
        parts += part
    }
}

/** Builds a sentence such as `eventText { text("wants to merge into "); branch("main") }` for [SubjectHeader] or an event. */
fun eventText(build: EventTextBuilder.() -> Unit): List<EventText> = EventTextBuilder().apply(build).build()

/** The facts all events have in common. */
internal class EventSource(val id: String, val createdAt: Instant, val actor: ActorFields?) {
    fun entry(change: TimelineChange) = TimelineEntry.Event(id, createdAt, actor?.toUi() ?: ActorUi.Ghost, change)

    fun entry(
        icon: ImageVector,
        tone: EventTone = EventTone.Default,
        subjects: List<LinkedSubject> = emptyList(),
        commits: List<CommitUi> = emptyList(),
        messageHtml: String? = null,
        text: EventTextBuilder.() -> Unit,
    ) = entry(TimelineChange.Other(icon, eventText(text), tone, subjects, commits, messageHtml))
}
