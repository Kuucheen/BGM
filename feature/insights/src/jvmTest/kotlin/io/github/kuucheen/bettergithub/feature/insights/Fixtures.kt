package io.github.kuucheen.bettergithub.feature.insights

/** Made-up answers in GitHub's format, for what only the maintainers of a repository can see. */
internal object Fixtures {
    val header = """
        {"data":{"repository":{"__typename":"Repository","id":"R_1","name":"app","owner":{"__typename":"Organization","id":"O_1",
        "login":"octo","avatarUrl":""},"visibility":"PUBLIC","isArchived":false,"isDisabled":false,"isTemplate":false,"isMirror":false,
        "hasIssuesEnabled":true,"hasDiscussionsEnabled":false,"hasProjectsEnabled":false,"hasWikiEnabled":false,
        "viewerPermission":"ADMIN","viewerCanAdminister":true,"defaultBranchRef":{"id":"B_1","name":"main"},
        "issues":{"totalCount":3},"pullRequests":{"totalCount":1}}}}
    """
    val security = """
        {"data":{"repository":{"__typename":"Repository","id":"R_1","isSecurityPolicyEnabled":false,"defaultBranchRef":{"id":"B_1","name":"main"},
        "inGitHub":null,"inRoot":null,"inDocs":null},"shared":null}}
    """

    private fun visits(name: String, base: Int) = """{"count":${base * 91},"uniques":${base * 12},"$name":[""" + (11..24).filter { it != 15 }.joinToString {
        """{"timestamp":"2026-12-${it}T00:00:00Z","count":${base * (it * 7 % 11 + 1)},"uniques":${base * (it * 7 % 11 + 1) / 4}}"""
    } + "]}"

    private const val PERSON = """{"login":"hubot","id":1,"avatar_url":""}"""
    private const val COMMON = """"html_url":"https://github.com/octo/app/security/1","created_at":"2026-12-10T10:00:00Z""""
    private const val DEPENDABOT = """{"number":12,"state":"open",$COMMON,
        "dependency":{"package":{"ecosystem":"npm","name":"tar-stream"},"manifest_path":"tools/build/package-lock.json","scope":"runtime","relationship":"transitive"},
        "security_advisory":{"ghsa_id":"GHSA-aaaa-bbbb-cccc","cve_id":"CVE-2026-12345","summary":"Files can be written outside of the target folder while unpacking an archive",
        "description":"### Impact","severity":"high","cvss":{"score":0,"vector_string":null},
        "cvss_severities":{"cvss_v3":{"vector_string":"CVSS:3.1/AV:N/AC:L/PR:N/UI:R/S:U/C:H/I:H/A:N","score":8.1},"cvss_v4":{"vector_string":null,"score":0.0}},
        "epss":{"percentage":0.00423,"percentile":0.6312},"cwes":[{"cwe_id":"CWE-22","name":"Improper Limitation of a Pathname to a Restricted Directory"}],
        "references":[{"url":"https://github.com/advisories/GHSA-aaaa-bbbb-cccc"}]},
        "security_vulnerability":{"package":{"ecosystem":"npm","name":"tar-stream"},"severity":"high","vulnerable_version_range":">= 2.0.0, < 3.1.8","first_patched_version":{"identifier":"3.1.8"}}"""
    private const val SCANNING = """{"number":4,"state":"open",$COMMON,
        "rule":{"id":"js/sql-injection","severity":"error","security_severity_level":"critical","description":"Database query built from user-controlled sources",
        "tags":["security","external/cwe/cwe-089"],"help":"# Database query"},"tool":{"name":"CodeQL","version":"2.24.1"},
        "most_recent_instance":{"ref":"refs/heads/main","state":"open","commit_sha":"6dcb09b5b57875f334f61aebed695e2e4193db5e",
        "message":{"text":"This query string depends on a user-provided value."},"location":{"path":"server/routes/search.js","start_line":42,"end_line":42},"classifications":[]}}"""
    private const val SECRET = """{"number":2,"state":"open",$COMMON,"secret_type":"github_personal_access_token",
        "secret_type_display_name":"GitHub Personal Access Token","validity":"active","publicly_leaked":true,"multi_repo":false,
        "push_protection_bypassed":true,"push_protection_bypassed_by":$PERSON,"push_protection_bypassed_at":"2026-12-10T10:00:00Z"}"""

    /** Ninety weeks, as `[week, additions, deletions]`. */
    val codeFrequency = List(90) { "[${1743292800L + it * 604_800L},${it * 37 % 101 * 40},${-(it * 53 % 89 * 25)}]" }.toString()

    /** By path below the repository. */
    val answers = mapOf(
        "traffic/views" to visits("views", 13),
        "traffic/clones" to visits("clones", 4),
        "traffic/popular/referrers" to """[{"referrer":"Google","count":412,"uniques":301},{"referrer":"news.ycombinator.com","count":97,"uniques":88}]""",
        "traffic/popular/paths" to """[{"path":"/octo/app","title":"octo/app: An example with a rather long description of what it does","count":820,"uniques":402},
            {"path":"/octo/app/blob/main/docs/getting-started.md","title":"app/docs/getting-started.md at main","count":120,"uniques":64}]""",
        "private-vulnerability-reporting" to """{"enabled":true}""",
        "dependabot/alerts" to "[$DEPENDABOT}]",
        "dependabot/alerts/12" to "$DEPENDABOT}",
        "code-scanning/alerts" to "[$SCANNING]",
        "code-scanning/alerts/4" to SCANNING,
        "secret-scanning/alerts" to "[$SECRET]",
        "secret-scanning/alerts/2" to SECRET,
        "secret-scanning/alerts/2/locations" to """[
            {"type":"commit","details":{"path":"config/deploy.yml","start_line":12.0,"end_line":12.0,"start_column":1,"end_column":40,"blob_sha":"a","commit_sha":"6dcb09b"}},
            {"type":"issue_comment","details":{"issue_comment_url":"","html_url":"https://github.com/octo/app/issues/3#issuecomment-1"}}]""",
    )

    const val DISMISSED = """$DEPENDABOT,"dismissed_by":$PERSON,"dismissed_at":"2026-12-24T10:00:00Z","dismissed_reason":"tolerable_risk",
        "dismissed_comment":"Only unpacks our own archives"}"""

    const val MARKDOWN = "<h3>Impact</h3><p>Archives with links can write files <code>outside</code> of the target folder. Everybody who unpacks archives from others is affected.</p>"
}
