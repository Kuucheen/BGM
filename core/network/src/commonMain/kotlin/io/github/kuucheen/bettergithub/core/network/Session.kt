package io.github.kuucheen.bettergithub.core.network

import kotlinx.serialization.Serializable

/** Where a GitHub instance lives: github.com or a GitHub Enterprise server. */
@Serializable
data class GitHubHost(
    val webUrl: String,
    val apiUrl: String,
    val graphqlUrl: String,
    val uploadUrl: String,
) {
    /** `github.com` or the enterprise host name. */
    val name: String get() = webUrl.substringAfter("://").trimEnd('/')

    companion object {
        val GitHubCom = GitHubHost(
            webUrl = "https://github.com",
            apiUrl = "https://api.github.com",
            graphqlUrl = "https://api.github.com/graphql",
            uploadUrl = "https://uploads.github.com",
        )

        /** [host] is a bare host name such as `github.example.com`, or `tenant.ghe.com` for data residency. */
        fun enterprise(host: String): GitHubHost {
            val name = host.trim().substringAfter("://").trimEnd('/').lowercase()
            return when {
                name == "github.com" || name.isEmpty() -> GitHubCom
                name.endsWith(".ghe.com") -> GitHubHost(
                    webUrl = "https://$name",
                    apiUrl = "https://api.$name",
                    graphqlUrl = "https://api.$name/graphql",
                    uploadUrl = "https://uploads.$name",
                )
                else -> GitHubHost(
                    webUrl = "https://$name",
                    apiUrl = "https://$name/api/v3",
                    graphqlUrl = "https://$name/api/graphql",
                    uploadUrl = "https://$name/api/uploads",
                )
            }
        }
    }
}

/** The credentials requests are made with. [cacheId] separates cached responses of different accounts. */
data class Session(
    val host: GitHubHost,
    val token: String?,
    val cacheId: String,
)

fun interface SessionProvider {
    fun current(): Session
}
