package io.github.kuucheen.bettergithub.feature.issues.create

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.IssueTypeUi
import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.conversation.form.YamlException
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryPermission
import io.github.kuucheen.bettergithub.feature.issues.detail.toUi
import io.github.kuucheen.bettergithub.feature.issues.graphql.NewIssueOptionsQuery
import io.github.kuucheen.bettergithub.feature.issues.graphql.fragment.MarkdownTemplate
import io.github.kuucheen.bettergithub.feature.issues.graphql.fragment.TemplateFolder
import kotlinx.coroutines.flow.catch

/** What people can start a new issue with. */
@Immutable
sealed interface IssueTemplate {
    val filename: String
    val name: String
    val about: String

    data class Markdown(
        override val filename: String,
        override val name: String,
        override val about: String,
        val title: String,
        val body: String,
        val labels: List<LabelUi>,
        val assignees: List<ActorUi>,
        val type: IssueTypeUi?,
    ) : IssueTemplate

    data class Form(override val filename: String, val form: IssueForm) : IssueTemplate {
        override val name get() = form.name
        override val about get() = form.description
    }
}

/** A page outside of the issues that a repository sends people to, for example its forum. */
@Immutable
data class ContactLink(val name: String, val about: String, val url: String)

/** What a repository offers for new issues. */
@Immutable
data class NewIssueOptions(
    val repositoryId: String,
    val templates: List<IssueTemplate>,
    val links: List<ContactLink>,
    val allowsBlank: Boolean,
    val canCreate: Boolean,
    /** Only people with a role in the repository may set labels and so on. */
    val canTriage: Boolean,
) {
    /** Without templates there is nothing to choose from. */
    val hasChoice: Boolean get() = templates.isNotEmpty() || links.isNotEmpty()
}

internal fun NewIssueOptionsQuery.Data.toOptions(): NewIssueOptions? {
    val repository = repository ?: return null
    val permission = repository.viewerPermission
    val canWrite = permission in setOf(RepositoryPermission.WRITE, RepositoryPermission.MAINTAIN, RepositoryPermission.ADMIN)
    // The files of the owner's `.github` repository only count when the repository has none itself.
    val folder = repository.forms?.templateFolder ?: defaults?.forms?.templateFolder ?: defaults?.rootForms?.templateFolder
    val markdown = repository.issueTemplates.orEmpty().map { it.markdownTemplate.toUi() }
    val securityPolicy = repository.securityPolicyUrl?.takeIf { repository.isSecurityPolicyEnabled == true }?.let {
        ContactLink("Report a security vulnerability", "Please review our security policy for more details", it)
    }
    return NewIssueOptions(
        repositoryId = repository.id,
        templates = (markdown + folder.forms()).distinctBy { it.filename }.sortedBy { it.filename },
        links = repository.contactLinks.orEmpty().map { ContactLink(it.name, it.about, it.url) } + listOfNotNull(securityPolicy),
        allowsBlank = repository.isBlankIssuesEnabled || canWrite,
        canCreate = repository.viewerCanCreateIssues,
        canTriage = canWrite || permission == RepositoryPermission.TRIAGE,
    )
}

/** The issue forms among the files. GitHub ignores broken ones as well. */
private fun TemplateFolder?.forms(): List<IssueTemplate.Form> = this?.onTree?.entries.orEmpty()
    .filter { file -> FORM_FILE.matches(file.name) && !CONFIG_FILE.matches(file.name) }
    .mapNotNull { file ->
        val text = file.`object`?.onBlob?.text ?: return@mapNotNull null
        try {
            IssueTemplate.Form(file.name, IssueForm.parse(text))
        } catch (_: YamlException) {
            null
        }
    }

private val FORM_FILE = Regex(""".*\.ya?ml""", RegexOption.IGNORE_CASE)
private val CONFIG_FILE = Regex("""config\.ya?ml""", RegexOption.IGNORE_CASE)

private fun MarkdownTemplate.toUi() = IssueTemplate.Markdown(
    filename = filename,
    name = name,
    about = about.orEmpty(),
    title = title.orEmpty(),
    body = body.orEmpty(),
    labels = labels?.nodes.orEmpty().mapNotNull { it?.labelFields?.toUi() },
    assignees = assignees.nodes.orEmpty().mapNotNull { it?.actorFields?.toUi() },
    type = type?.issueTypeFields?.toUi(),
)
