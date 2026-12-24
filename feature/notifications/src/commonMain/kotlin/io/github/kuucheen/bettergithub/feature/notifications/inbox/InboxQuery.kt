package io.github.kuucheen.bettergithub.feature.notifications.inbox

import io.github.kuucheen.bettergithub.feature.notifications.NotificationThread
import kotlinx.serialization.Serializable

/**
 * A filter in the syntax of the search box on github.com/notifications, such as `repo:cli/cli reason:mention`.
 *
 * As there, values of the same qualifier are alternatives while different qualifiers all have to match. On top of
 * that, `is:issue` and `is:pr` are told apart, a leading `-` excludes, and other words search in the title.
 */
data class InboxQuery(val terms: List<Term> = emptyList()) {
    /** [qualifier] is empty for plain words. */
    data class Term(val qualifier: String, val value: String, val excluded: Boolean = false) {
        override fun toString() = buildString {
            if (excluded) append('-')
            if (qualifier.isNotEmpty()) append(qualifier).append(':')
            append(if (value.any { it.isWhitespace() }) "\"$value\"" else value)
        }
    }

    val isEmpty get() = terms.isEmpty()

    /** `is:done` and `is:saved` don't describe a notification but where to look for it. */
    val view: InboxView?
        get() = when {
            has("is", "done") -> InboxView.Done
            has("is", "saved") -> InboxView.Saved
            else -> null
        }

    fun has(qualifier: String, value: String) = Term(qualifier, value) in terms

    fun toggle(qualifier: String, value: String): InboxQuery {
        val term = Term(qualifier, value)
        return InboxQuery(if (term in terms) terms - term else terms + term)
    }

    fun with(qualifier: String, values: Collection<String>): InboxQuery =
        InboxQuery(terms.filterNot { it.qualifier == qualifier } + values.map { Term(qualifier, it) })

    fun values(qualifier: String): List<String> = terms.filter { it.qualifier == qualifier && !it.excluded }.map { it.value }

    fun matches(thread: NotificationThread): Boolean {
        val (excluded, wanted) = terms.partition { it.excluded }
        if (excluded.any { it.matches(thread) }) return false
        val (words, qualified) = wanted.partition { it.qualifier.isEmpty() }
        return words.all { it.matches(thread) } && qualified.groupBy { it.group() }.values.all { same -> same.any { it.matches(thread) } }
    }

    override fun toString() = terms.joinToString(" ")

    /** `is:unread is:issue` means unread issues, although both are written with `is:`. */
    private fun Term.group() = if (qualifier == "is" && value in states) "state" else qualifier

    private fun Term.matches(thread: NotificationThread): Boolean = when (qualifier) {
        "is" -> when (value) {
            "unread" -> thread.unread
            "read" -> !thread.unread
            in views -> true
            else -> value in thread.type.queryNames
        }
        "reason" -> if (value == "participating") thread.reason.isParticipating else value == thread.reason.queryName
        "repo" -> value.equals(thread.repository.fullName, ignoreCase = true)
        "org" -> value.equals(thread.repo.owner, ignoreCase = true)
        else -> listOf(thread.subject.title, thread.repository.fullName, "#${thread.number}").any { it.contains(value, ignoreCase = true) }
    }

    companion object {
        private val qualifiers = setOf("is", "reason", "repo", "org")
        private val states = setOf("unread", "read")
        private val views = setOf("done", "saved")
        private val pattern = Regex("""(-?)(?:([a-zA-Z]+):)?(?:"([^"]*)"?|(\S+))""")

        fun parse(text: String): InboxQuery = InboxQuery(
            pattern.findAll(text).mapNotNull { match ->
                val (minus, name, quoted, plain) = match.destructured
                val value = quoted.ifEmpty { plain }
                val qualifier = name.lowercase()
                when {
                    value.isEmpty() -> null
                    // Still being typed.
                    name.isEmpty() && value.endsWith(':') && value.dropLast(1).lowercase() in qualifiers -> null
                    qualifier in qualifiers -> Term(qualifier, if (qualifier in setOf("is", "reason")) value.lowercase().replace('_', '-') else value, minus.isNotEmpty())
                    else -> Term("", if (qualifier.isEmpty()) value else "$name:$value", minus.isNotEmpty())
                }
            }.distinct().toList(),
        )
    }
}

enum class InboxView(val title: String) { Inbox("Inbox"), Saved("Saved"), Done("Done") }

/** A filter the user gave a name. */
@Serializable
data class CustomFilter(val name: String, val query: String)

/** The filters github.com offers in the inbox of everybody. */
val defaultFilters = listOf(
    CustomFilter("Assigned", "reason:assign"),
    CustomFilter("Participating", "reason:participating"),
    CustomFilter("Mentioned", "reason:mention"),
    CustomFilter("Team mentioned", "reason:team-mention"),
    CustomFilter("Review requested", "reason:review-requested"),
)
