package io.github.kuucheen.bettergithub.feature.projects

import io.github.kuucheen.bettergithub.feature.projects.model.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus

/** Responses about an invented project, because the token used for tests can't read real ones. Dates are relative to today. */
object ProjectFixture {
    private val today = today()
    private fun day(offset: Int) = "${today.plus(offset, DateTimeUnit.DAY)}"
    private fun time(offset: Int) = "${day(offset)}T09:00:00Z"

    val responses: Map<String, String> = mapOf(
        "ProjectDetails" to """{"data":{"viewer":{"id":"U1","login":"monalisa"},"repositoryOwner":{"__typename":"Organization",
            "id":"O1","projectV2":${project()}}}}""",
        "ProjectItems" to itemsPage(),
        "OwnerProjectList" to projectList(),
        "ProjectStatusUpdates" to statusUpdates(),
        "ItemText" to """{"data":{"node":{"__typename":"Issue","id":"I1","body":"",
            "bodyHTML":"<p>Boards with <strong>500 items</strong> crash on older phones.</p><ul><li>Android 9</li></ul>"}}}""",
        "FindContent" to """{"data":{"search":{"nodes":[]}}}""",
        "ProjectWorkflows" to """{"data":{"node":{"__typename":"ProjectV2","id":"P1","workflows":{"nodes":[{"id":"W1","number":1,
            "name":"Item closed","enabled":true},{"id":"W2","number":2,"name":"Auto-archive items","enabled":false}]}}}}""",
    )

    private fun summary(
        number: Int, title: String, description: String?, status: String? = null, items: Int = 24, public: Boolean = true,
        template: Boolean = false, age: Int = 1,
    ) = """"__typename":"ProjectV2","id":"P$number","number":$number,"title":"$title",
        "shortDescription":${description?.let { "\"$it\"" }},"public":$public,
        "closed":false,"template":$template,"updatedAt":"${time(-age)}","url":"https://github.com/orgs/octo-org/projects/$number",
        "viewerCanUpdate":true,
        "owner":{"__typename":"Organization","id":"O1","login":"octo-org"},"items":{"totalCount":$items},
        "statusUpdates":{"nodes":[${status?.let { """{"id":"S1","status":"$it"}""" }.orEmpty()}]}"""

    private fun projectList(): String {
        val projects = listOf(
            summary(12, "Mobile roadmap", "What the mobile team works on this quarter, and what comes next.", "ON_TRACK", 9),
            summary(9, "Design system migration to the next generation of components", "Moving every screen to the new tokens.",
                "AT_RISK", 148, public = false, age = 3),
            summary(7, "Bug triage", null, items = 1204, age = 9),
            summary(3, "Release checklist", "Copy this for every release.", items = 18, template = true, age = 40),
        ).joinToString(",") { "{$it}" }
        return """{"data":{"repositoryOwner":{"__typename":"Organization","id":"O1","login":"octo-org","viewerIsAMember":true,
            "projectsV2":{"pageInfo":{"hasNextPage":false,"endCursor":null},"nodes":[$projects]},"open":{"totalCount":4},
            "closed":{"totalCount":2}}}}"""
    }

    private fun field(id: String, name: String, type: String) =
        """{"__typename":"ProjectV2Field","id":"$id","name":"$name","dataType":"$type","issueField":null}"""

    private fun select(id: String, name: String, vararg options: Pair<String, String>) =
        """{"__typename":"ProjectV2SingleSelectField","id":"$id","name":"$name","dataType":"SINGLE_SELECT","issueField":null,"options":[${
            options.joinToString(",") { (option, color) ->
                val description = if (option == "In progress") "This is actively being worked on" else ""
                """{"id":"${option.lowercase()}","name":"$option","description":"$description","color":"$color"}"""
            }
        }]}"""

    private fun project(): String {
        fun iteration(number: Int, start: Int) = """{"__typename":"ProjectV2IterationFieldIteration","id":"s$number",
            "title":"Sprint $number","startDate":"${day(start)}","duration":14}"""
        val fields = listOf(
            field("title", "Title", "TITLE"),
            field("assignees", "Assignees", "ASSIGNEES"),
            select("status", "Status", "Todo" to "GREEN", "In progress" to "YELLOW", "In review" to "PINK", "Done" to "PURPLE"),
            select("priority", "Priority", "Urgent" to "RED", "High" to "ORANGE", "Medium" to "BLUE", "Low" to "GRAY"),
            field("points", "Estimate", "NUMBER"),
            """{"__typename":"ProjectV2IterationField","id":"sprint","name":"Sprint","dataType":"ITERATION",
                "configuration":{"duration":14,
                "iterations":[${iteration(8, -4)},${iteration(9, 10)}],"completedIterations":[${iteration(7, -18)}]}}""",
            field("start", "Start date", "DATE"),
            field("target", "Target date", "DATE"),
            field("labels", "Labels", "LABELS"),
            field("milestone", "Milestone", "MILESTONE"),
            field("repo", "Repository", "REPOSITORY"),
            field("pulls", "Linked pull requests", "LINKED_PULL_REQUESTS"),
            field("progress", "Sub-issues progress", "SUB_ISSUES_PROGRESS"),
        )
        val views = listOf(
            view(1, "Board", "BOARD_LAYOUT", listOf("title", "assignees", "status", "priority", "points", "labels"),
                columnsBy = "status"),
            view(2, "Backlog", "TABLE_LAYOUT", listOf("title", "status", "priority", "points", "assignees", "sprint", "labels",
                "progress"), groupBy = "priority"),
            view(3, "Roadmap", "ROADMAP_LAYOUT", listOf("title")),
            view(4, "Current sprint", "TABLE_LAYOUT", listOf("title", "status"), filter = "sprint:@current"),
        )
        return "{" + summary(12, "Mobile roadmap", "What the mobile team works on this quarter, and what comes next.", "ON_TRACK", 9) +
            """,
            "readme":"# Goals","fields":{"nodes":[${fields.joinToString(",")}]},"views":{"nodes":[${views.joinToString(",")}]},
            "repositories":{"nodes":[{"id":"R1","name":"mobile","owner":{"login":"octo-org"}}]}}"""
    }

    private fun reference(id: String) = """{"__typename":"ProjectV2Field","id":"$id"}"""

    private fun view(
        number: Int, name: String, layout: String, fields: List<String>, columnsBy: String? = null, groupBy: String? = null,
        filter: String = "",
    ) = """{"__typename":"ProjectV2View","id":"V$number","number":$number,"name":"$name","layout":"$layout","filter":"$filter",
        "configuration":{"visibleFields":{"nodes":[${fields.joinToString(",", transform = ::reference)}]}},
        "groupByFields":{"nodes":[${groupBy?.let(::reference).orEmpty()}]},
        "verticalGroupByFields":{"nodes":[${columnsBy?.let(::reference).orEmpty()}]},
        "sortByFields":{"nodes":[]}}"""

    private fun person(id: String, login: String, avatar: Int) = """{"__typename":"User","id":"$id","login":"$login",
        "url":"https://github.com/$login",
        "smallAvatarUrl":"https://avatars.githubusercontent.com/u/$avatar?s=100","name":null}"""

    private val monalisa get() = person("U1", "monalisa", 583231)
    private val hubot get() = person("U2", "hubot", 480938)

    private fun value(type: String, field: String, content: String) = """{"__typename":"ProjectV2ItemField${type}Value",$content,
        "field":${reference(field)}}"""

    private fun values(status: String?, priority: String?, points: Int?, sprint: Int?, start: Int?, target: Int?) = listOfNotNull(
        status?.let { value("SingleSelect", "status", """"optionId":"$it"""") },
        priority?.let { value("SingleSelect", "priority", """"optionId":"$it"""") },
        points?.let { value("Number", "points", """"number":$it.0""") },
        sprint?.let { value("Iteration", "sprint", """"iterationId":"s$it"""") },
        start?.let { value("Date", "start", """"date":"${day(it)}"""") },
        target?.let { value("Date", "target", """"date":"${day(it)}"""") },
    ).joinToString(",")

    private const val REPOSITORY = """{"id":"R1","name":"mobile","isPrivate":false,"owner":{"__typename":"Organization",
        "login":"octo-org"}}"""

    private fun issue(
        number: Int, title: String, status: String?, priority: String? = null, points: Int? = null, sprint: Int? = null,
        start: Int? = null, target: Int? = null,
        people: List<String> = emptyList(), labels: List<Pair<String, String>> = emptyList(), closed: Boolean = false,
        progress: Pair<Int, Int> = 0 to 0,
    ) = """{"__typename":"ProjectV2Item","id":"item$number","type":"ISSUE","createdAt":"${time(-30)}","updatedAt":"${time(-2)}",
        "content":{"__typename":"Issue","id":"I$number","number":$number,"title":"$title",
        "url":"https://github.com/octo-org/mobile/issues/$number",
        "issueState":"${if (closed) "CLOSED" else "OPEN"}","issueStateReason":${if (closed) "\"COMPLETED\"" else null},
        "repository":$REPOSITORY,
        "closedAt":${if (closed) "\"${time(-3)}\"" else null},"viewerCanLabel":true,
        "assignedActors":{"nodes":[${people.joinToString(",")}]},
        "labels":{"nodes":[${labels.joinToString(",") { (name, color) ->
        """{"__typename":"Label","id":"L$name","name":"$name","color":"$color","description":null}""" }}]},
        "milestone":null,"issueType":null,"parent":null,"subIssuesSummary":{"completed":${progress.first},"total":${progress.second}},
        "closedByPullRequestsReferences":{"nodes":[]}},
        "fieldValues":{"nodes":[${values(status, priority, points, sprint, start, target)}]}}"""

    private fun draft(id: String, title: String, status: String?) = """{"__typename":"ProjectV2Item","id":"$id","type":"DRAFT_ISSUE",
        "createdAt":"${time(-3)}",
        "updatedAt":"${time(-1)}","content":{"__typename":"DraftIssue","id":"D$id","title":"$title","assignees":{"nodes":[]}},
        "fieldValues":{"nodes":[${values(status, null, null, null, null, null)}]}}"""

    private fun itemsPage(): String {
        val bug = "bug" to "d73a4a"
        val ui = "area: ui" to "1d76db"
        val items = listOf(
            issue(214, "Crash when opening a board with more than 500 items", "in progress", "urgent", 5, 8, -3, 4,
                listOf(monalisa, hubot), listOf(bug, ui)),
            issue(198, "Offline mode for boards and tables", "todo", "high", 8, 9, 10, 32, listOf(hubot),
                listOf("enhancement" to "a2eeef"), progress = 2 to 7),
            issue(221, "Support swipe actions in every list", "todo", "medium", 3, 9, 12, 20, labels = listOf(ui)),
            issue(230, "Long titles overflow the header of the detail screen when the font size of the system is set to large",
                "todo", "low", 1, labels = listOf(bug)),
            issue(187, "Dark high contrast theme", "in progress", "medium", 5, 8, -10, 2, listOf(monalisa), listOf(ui)),
            issue(176, "Reduce start time by a third", "in review", "high", 3, 8, -12, -1, listOf(hubot),
                listOf("performance" to "fbca04")),
            issue(160, "New sign-in flow", "done", "high", 8, 7, -30, -16, listOf(monalisa), closed = true, progress = 4 to 4),
            draft("draft1", "Talk to the design team about empty states", "todo"),
            draft("draft2", "Widget for the home screen?", null),
        )
        return """{"data":{"node":{"__typename":"ProjectV2","id":"P12","items":{"totalCount":${items.size},
            "pageInfo":{"hasNextPage":false,"endCursor":null},"nodes":[${items.joinToString(",")}]}}}}"""
    }

    private fun statusUpdates(): String {
        fun update(id: String, status: String, body: String, age: Int) = """{"__typename":"ProjectV2StatusUpdate","id":"$id",
            "status":"$status","body":"$body",
            "bodyHTML":"<p>$body</p>","startDate":"${day(-20)}","targetDate":"${day(40)}","createdAt":"${time(-age)}",
            "updatedAt":"${time(-age)}","creator":$monalisa}"""
        val updates = listOf(
            update("S1", "ON_TRACK", "The crash on older phones is nearly fixed. Offline mode starts next sprint.", 2),
            update("S0", "AT_RISK", "We are waiting for a decision about the sign-in flow.", 16),
        )
        return """{"data":{"node":{"__typename":"ProjectV2","id":"P12","statusUpdates":{"totalCount":2,
            "pageInfo":{"hasNextPage":false,"endCursor":null},"nodes":[${updates.joinToString(",")}]}}}}"""
    }
}
