package io.github.kuucheen.bettergithub.feature.settings

private const val AVATAR = "https://avatars.githubusercontent.com/u/583231?v=4"
private const val ORGANIZATION_AVATAR = "https://avatars.githubusercontent.com/u/9919?v=4"

private val usage = (1..24).flatMap { day ->
    listOf(
        usageItem(day, "Actions", "Actions Linux", 40 + day * 7 % 60, "Minutes", 0.006),
        usageItem(day, "Actions", "Actions macOS", day % 5 * 4, "Minutes", 0.062),
        usageItem(day, "Actions", "Actions storage", 18, "GigabyteHours", 0.0003),
        usageItem(day, "Copilot", "Copilot Premium Request", day * 3 % 14, "Requests", 0.04),
    )
}.joinToString()

private fun usageItem(day: Int, product: String, sku: String, quantity: Int, unit: String, price: Double): String {
    val gross = quantity * price
    val net = if (product == "Copilot" && day > 20) gross else 0.0
    return """{"date":"2026-12-$day","product":"$product","sku":"$sku","quantity":$quantity,"unitType":"$unit","pricePerUnit":$price,
        "grossAmount":$gross,"discountAmount":${gross - net},"netAmount":$net,"repositoryName":"hello-world"}"""
}

/** Answers for the made-up account of the octocat, by path. */
internal val answers: Map<String, String> = mapOf(
    "/user" to """{"id":583231,"login":"octocat","name":"The Octocat","avatar_url":"$AVATAR","bio":"I like fish and Git.","company":"@github",
        "location":"San Francisco","blog":"https://github.blog","twitter_username":"github","hireable":false}""",
    "/rate_limit" to """{"resources":{"core":{"limit":5000,"remaining":4321,"reset":1798146000},
        "graphql":{"limit":5000,"remaining":310,"reset":1798146000},"search":{"limit":30,"remaining":30,"reset":1798146000}}}""",
    "/user/emails" to """[{"email":"octocat@github.com","primary":true,"verified":true,"visibility":"private"},
        {"email":"a.very.long.address.that.does.not.fit@subdomain.example.com","primary":false,"verified":true,"visibility":null},
        {"email":"new@example.com","primary":false,"verified":false,"visibility":null}]""",
    "/user/keys" to """[{"id":1,"key":"$SSH_KEY","title":"Work laptop","created_at":"2024-02-01T10:00:00Z","last_used":"2026-12-20T10:00:00Z"},
        {"id":2,"key":"$SSH_KEY","title":"Build server","created_at":"2022-02-01T10:00:00Z","read_only":true}]""",
    "/user/ssh_signing_keys" to "[]",
    "/user/gpg_keys" to """[{"id":3,"key_id":"3262EFF25BA0D270","name":"Release key","emails":[{"email":"octocat@github.com","verified":true}],
        "created_at":"2021-05-01T10:00:00Z","expires_at":"2023-05-01T10:00:00Z","revoked":false}]""",
    "/user/blocks" to """[{"login":"spammer-1","avatar_url":"$AVATAR","type":"User"},{"login":"bad-org","avatar_url":"$ORGANIZATION_AVATAR","type":"Organization"}]""",
    "/user/social_accounts" to """[{"provider":"mastodon","url":"https://mastodon.social/@octocat"},{"provider":"generic","url":"https://example.com/octocat"}]""",
    "/user/repository_invitations" to """[{"id":1,"permissions":"write","created_at":"2026-12-22T10:00:00Z","expired":false,
        "inviter":{"login":"hubot","avatar_url":"$AVATAR"},"repository":{"full_name":"hubot/a-repository-with-quite-a-long-name",
        "description":"Everything about robots, their parts, and how to put them together without losing a screw.","owner":{"login":"hubot","avatar_url":"$AVATAR"}}}]""",
    "/user/memberships/orgs" to """[{"state":"pending","role":"admin","organization":{"login":"octo-org","avatar_url":"$ORGANIZATION_AVATAR","description":"The octopus organization"}}]""",
    "/graphql" to """{"data":{"viewer":{"__typename":"User","id":"U1","savedReplies":{"totalCount":2,"pageInfo":{"hasNextPage":false,"endCursor":null},"nodes":[
        {"__typename":"SavedReply","id":"1","title":"Duplicate","body":"Duplicate of #"},
        {"__typename":"SavedReply","id":"2","title":"Needs reproduction","body":"Thank you for the report! Could you add a small project that shows the problem? Without one we can only guess, and guessing usually takes longer for everyone involved."}]}}}}""",
    "/users/octocat/settings/billing/usage" to """{"usageItems":[$usage]}""",
)
