package io.github.kuucheen.bettergithub.feature.issues.detail

/** Changes the loaded issue at once, saves that, and undoes it when saving fails. */
internal fun interface IssueChanger {
    fun change(apply: (IssueDetails) -> IssueDetails, undo: (IssueDetails) -> IssueDetails, save: suspend () -> Unit)
}

/** Connects the issue with others: sub-issues, its parent, and issues that block each other. */
class RelationsController internal constructor(private val api: IssueApi, private val changer: IssueChanger) {
    fun addSubIssue(issue: IssueDetails, child: RelatedIssueUi) {
        if (child in issue.relations.subIssues) return
        change(issue, { it.copy(subIssues = it.subIssues + child) }) { api.addSubIssue(issue.subject.id, child.id) }
    }

    fun removeSubIssue(issue: IssueDetails, child: RelatedIssueUi) =
        change(issue, { it.copy(subIssues = it.subIssues - child) }) { api.removeSubIssue(issue.subject.id, child.id) }

    /** Moves a sub-issue by [steps], which is negative for up. */
    fun moveSubIssue(issue: IssueDetails, child: RelatedIssueUi, steps: Int) {
        val moved = issue.relations.subIssues.moved(child, steps)
        val position = moved.indexOf(child)
        change(issue, { it.copy(subIssues = moved) }) {
            val previous = moved.getOrNull(position - 1)
            val next = moved.getOrNull(position + 1)
            api.moveSubIssue(issue.subject.id, child.id, afterId = previous?.id, beforeId = next?.id)
        }
    }

    /** Null takes the issue out of its parent. */
    fun setParent(issue: IssueDetails, parent: RelatedIssueUi?) {
        val before = issue.relations.parent
        change(issue, { it.copy(parent = parent) }) {
            when {
                parent != null -> api.addSubIssue(parent.id, issue.subject.id)
                before != null -> api.removeSubIssue(before.id, issue.subject.id)
            }
        }
    }

    fun addBlockedBy(issue: IssueDetails, other: RelatedIssueUi) {
        if (other in issue.relations.blockedBy) return
        change(issue, { it.copy(blockedBy = it.blockedBy + other) }) { api.addBlockedBy(issue.subject.id, other.id) }
    }

    fun removeBlockedBy(issue: IssueDetails, other: RelatedIssueUi) =
        change(issue, { it.copy(blockedBy = it.blockedBy - other) }) { api.removeBlockedBy(issue.subject.id, other.id) }

    fun addBlocking(issue: IssueDetails, other: RelatedIssueUi) {
        if (other in issue.relations.blocking) return
        change(issue, { it.copy(blocking = it.blocking + other) }) { api.addBlockedBy(other.id, issue.subject.id) }
    }

    fun removeBlocking(issue: IssueDetails, other: RelatedIssueUi) =
        change(issue, { it.copy(blocking = it.blocking - other) }) { api.removeBlockedBy(other.id, issue.subject.id) }

    private fun change(issue: IssueDetails, apply: (IssueRelationships) -> IssueRelationships, save: suspend () -> Unit) =
        changer.change({ it.copy(relations = apply(it.relations)) }, { it.copy(relations = issue.relations) }, save)
}

/** The list with [item] moved by [steps], but not beyond its ends. */
internal fun <T> List<T>.moved(item: T, steps: Int): List<T> {
    val target = (indexOf(item) + steps).coerceIn(indices)
    return (this - item).toMutableList().apply { add(target, item) }
}
