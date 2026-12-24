package io.github.kuucheen.bettergithub.core.conversation

import com.apollographql.apollo.api.Adapter
import com.apollographql.apollo.api.AnyAdapter
import com.apollographql.apollo.api.CompiledField
import com.apollographql.apollo.api.CustomScalarAdapters
import com.apollographql.apollo.api.Query
import com.apollographql.apollo.api.json.JsonReader
import com.apollographql.apollo.api.json.JsonWriter
import com.apollographql.apollo.api.json.MapJsonReader
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.CommentFieldsImpl_ResponseAdapter
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.IssueMetadataImpl_ResponseAdapter
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.IssueTimelineItemImpl_ResponseAdapter
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.PullMetadataImpl_ResponseAdapter
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.PullTimelineItemImpl_ResponseAdapter
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueState
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestState
import java.io.File

internal data class LiveSubject(
    val title: String,
    val state: SubjectState,
    val body: CommentUi,
    val metadata: SubjectMetadata,
    val timeline: List<TimelineEntry>,
) : Query.Data

/**
 * Loads an issue or pull request with the fragments of this module. Queries can only be generated for the main source set,
 * where this one would be unused, so the test puts it together from the fragment files.
 */
internal class LiveSubjectQuery(private val repo: RepoId, private val number: Int, private val kind: SubjectKind) : Query<LiveSubject> {
    private val isPull = kind == SubjectKind.PullRequest
    private val type = if (isPull) "PullRequest" else "Issue"

    override fun id() = "live"
    override fun name() = "Live"

    override fun document(): String {
        val metadata = if (isPull) "PullMetadata" else "IssueMetadata"
        val item = if (isPull) "PullTimelineItem" else "IssueTimelineItem"
        val types = (if (isPull) PULL_TIMELINE_TYPES else ISSUE_TIMELINE_TYPES).joinToString(" ") { it.toString() }
        val query = """
            query Live(${'$'}withProjects: Boolean!) {
              repository(owner: "${repo.owner}", name: "${repo.name}") {
                subject: ${if (isPull) "pullRequest" else "issue"}(number: $number) {
                  title
                  state
                  ...CommentFields
                  ...$metadata
                  timelineItems(first: 100, itemTypes: [$types]) {
                    nodes {
                      ...$item
                    }
                  }
                }
              }
            }
        """.trimIndent()
        return (query + fragmentsFor(query)).replace("{\n", "{\n__typename\n")
    }

    override fun serializeVariables(writer: JsonWriter, customScalarAdapters: CustomScalarAdapters, withDefaultValues: Boolean) {
        writer.name("withProjects").value(false)
    }

    override fun rootField(): CompiledField = error("Only needed by Apollo's cache")

    override fun adapter(): Adapter<LiveSubject> = object : Adapter<LiveSubject> {
        override fun fromJson(reader: JsonReader, customScalarAdapters: CustomScalarAdapters): LiveSubject {
            val data = AnyAdapter.fromJson(reader, customScalarAdapters) as Map<*, *>
            return parse((data["repository"] as Map<*, *>)["subject"].asObject(), customScalarAdapters)
        }

        override fun toJson(writer: JsonWriter, customScalarAdapters: CustomScalarAdapters, value: LiveSubject) = error("Never sent")
    }

    private fun parse(subject: Map<String, Any?>, scalars: CustomScalarAdapters): LiveSubject {
        fun <T> Adapter<T>.read(json: Map<String, Any?>): T = fromJson(MapJsonReader(json).beginObject(), scalars)
        val nodes = (subject["timelineItems"].asObject()["nodes"] as List<*>).map { it.asObject() }
        val state = subject["state"] as String
        return LiveSubject(
            title = subject["title"] as String,
            state = if (isPull) {
                pullSubjectState(PullRequestState.safeValueOf(state), isDraft = false)
            } else {
                issueSubjectState(IssueState.safeValueOf(state), reason = null)
            },
            body = CommentFieldsImpl_ResponseAdapter.CommentFields.read(subject).toUi(),
            metadata = if (isPull) {
                PullMetadataImpl_ResponseAdapter.PullMetadata.read(subject).toUi(repo, number)
            } else {
                IssueMetadataImpl_ResponseAdapter.IssueMetadata.read(subject).toUi(repo, number)
            },
            timeline = nodes.mapNotNull {
                if (isPull) {
                    PullTimelineItemImpl_ResponseAdapter.PullTimelineItem.read(it).toEntry(number)
                } else {
                    IssueTimelineItemImpl_ResponseAdapter.IssueTimelineItem.read(it).toEntry(number)
                }
            },
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun Any?.asObject() = this as Map<String, Any?>
}

private val SPREAD = Regex("""\.\.\.([A-Z]\w+)""")

private val fragments: Map<String, String> by lazy {
    File("src/commonMain/graphql").listFiles().orEmpty().flatMap { file ->
        Regex("""^fragment (\w+) .*?^}""", setOf(RegexOption.MULTILINE, RegexOption.DOT_MATCHES_ALL)).findAll(file.readText()).toList()
    }.associate { it.groupValues[1] to it.value }
}

/** All fragments a query uses, directly or through other fragments. */
private fun fragmentsFor(query: String): String {
    val found = linkedSetOf<String>()
    fun collect(text: String) {
        SPREAD.findAll(text).map { it.groupValues[1] }.forEach { if (found.add(it)) collect(fragments.getValue(it)) }
    }
    collect(query)
    return found.joinToString("") { "\n" + fragments.getValue(it) }
}
