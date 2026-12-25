package io.github.kuucheen.bettergithub.feature.insights.alerts

internal enum class AlertSort(val title: String, val sort: String, val direction: String) {
    Newest("Newest", "created", "desc"),
    Oldest("Oldest", "created", "asc"),
    RecentlyUpdated("Recently updated", "updated", "desc"),
    LeastRecentlyUpdated("Least recently updated", "updated", "asc"),
}

/** What a list of alerts shows. Null means everything. */
internal data class AlertFilter(
    val isOpen: Boolean = true,
    val severity: Severity? = null,
    val sort: AlertSort = AlertSort.Newest,
    /** Dependabot only. */
    val ecosystem: String? = null,
    /** Dependabot only: `runtime` or `development`. */
    val scope: String? = null,
    /** Secret scanning only: `active`, `inactive` or `unknown`. */
    val validity: String? = null,
) {
    fun parameters(kind: AlertKind): List<Pair<String, Any?>> = buildList {
        add("state" to state(kind))
        add("sort" to sort.sort)
        add("direction" to sort.direction)
        when (kind) {
            AlertKind.Dependabot -> {
                add("severity" to severity?.value)
                add("ecosystem" to ecosystem)
                add("scope" to scope)
            }
            AlertKind.CodeScanning -> add("severity" to severity?.value)
            AlertKind.SecretScanning -> {
                add("validity" to validity)
                add("hide_secret" to true)
            }
        }
    }.filter { it.second != null }

    private fun state(kind: AlertKind): String = when {
        isOpen -> "open"
        kind == AlertKind.Dependabot -> "auto_dismissed,dismissed,fixed"
        kind == AlertKind.CodeScanning -> "closed"
        else -> "resolved"
    }
}
