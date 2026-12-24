package io.github.kuucheen.bettergithub.feature.auth

import io.github.kuucheen.bettergithub.core.network.GitHubHost
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SignInInputTest {
    @Test
    fun findsHostNames() {
        assertEquals("github.example.com", hostName(" https://GitHub.example.com/login?x=1 "))
        assertEquals("github.com", hostName("www.github.com"))
        assertEquals("localhost:8443", hostName("localhost:8443"))
        assertNull(hostName("not a host"))
        assertNull(hostName(""))
    }

    @Test
    fun recognizesWhatIsNoToken() {
        assertNull(tokenProblem("ghp_" + "a".repeat(36)))
        assertNotNull(tokenProblem("ghp_short"))
        assertNotNull(tokenProblem("ssh-ed25519 AAAA"))
        assertNotNull(tokenProblem("ghp_" + "a".repeat(20) + "\n" + "b".repeat(20)))
    }

    @Test
    fun knowsWhichScopesAreMissing() {
        val all = GitHubHost.GitHubCom.scopes().map { it.name }.toSet()
        assertTrue(GitHubHost.GitHubCom.missingScopes(all).isEmpty())
        // Classic tokens don't list what another scope includes.
        assertTrue(GitHubHost.GitHubCom.missingScopes(all - "admin:repo_hook").isEmpty())
        assertEquals(listOf("gist"), GitHubHost.GitHubCom.missingScopes(all - "gist").map { it.name })
        assertEquals(listOf("repo", "admin:repo_hook"), GitHubHost.GitHubCom.missingScopes(all - "repo" - "admin:repo_hook").map { it.name })
    }

    @Test
    fun offersOnlyScopesTheServerHas() {
        val server = GitHubHost.enterprise("github.example.com")
        assertTrue(server.scopes().none { it.name in setOf("codespace", "copilot") })
        assertTrue(GitHubHost.enterprise("octo.ghe.com").scopes().any { it.name == "copilot" })
        assertTrue(server.newTokenUrl().startsWith("https://github.example.com/settings/tokens/new?scopes=repo,"))
    }
}
