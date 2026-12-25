package io.github.kuucheen.bettergithub.feature.reposettings

import com.ionspin.kotlin.crypto.LibsodiumInitializer
import com.ionspin.kotlin.crypto.box.Box
import io.github.kuucheen.bettergithub.feature.reposettings.integrations.PropertyDefinition
import io.github.kuucheen.bettergithub.feature.reposettings.integrations.PropertyValue
import io.github.kuucheen.bettergithub.feature.reposettings.integrations.isPublicKey
import io.github.kuucheen.bettergithub.feature.reposettings.integrations.mergeProperties
import io.github.kuucheen.bettergithub.feature.reposettings.pages.PagesModel
import io.github.kuucheen.bettergithub.feature.reposettings.secrets.EntryDraft
import io.github.kuucheen.bettergithub.feature.reposettings.secrets.SecretStore
import io.github.kuucheen.bettergithub.feature.reposettings.secrets.SecretsModel
import io.github.kuucheen.bettergithub.feature.reposettings.secrets.nameProblem
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalUnsignedTypes::class)
class SettingsLogicTest : ModelTest() {
    @Test
    fun secretsAreOnlySentEncrypted() = runTest(scheduler) {
        LibsodiumInitializer.initialize()
        val key = Base64.encode(Box.keypair().publicKey.toByteArray())
        val fake = FakeGitHub(scheduler, mapOf("/repos/octo/hello/dependabot/secrets/public-key" to """{"key_id":"9","key":"$key"}"""))
        SecretsModel(repo, SecretStore.Dependabot, fake.client).save(EntryDraft(null, "TOKEN", "hunter2"))
        advanceUntilIdle()
        val change = fake.changes.single()
        assertEquals("PUT" to "/repos/octo/hello/dependabot/secrets/TOKEN", change.method to change.path)
        assertEquals(setOf("encrypted_value", "key_id"), change.body?.jsonObject?.keys)
        assertFalse("hunter2" in change.toString())
    }

    @Test
    fun anExistingSecretIsNotReplacedByANewOne() = runTest(scheduler) {
        val fake = FakeGitHub(scheduler, mapOf("/repos/octo/hello/dependabot/secrets/TOKEN" to """{"name":"TOKEN"}"""))
        val model = SecretsModel(repo, SecretStore.Dependabot, fake.client)
        val draft = EntryDraft(null, "TOKEN", "hunter2")
        model.edit(draft)
        model.save(draft)
        advanceUntilIdle()
        assertTrue(fake.changes.isEmpty())
        assertEquals(draft, model.draft.value)
        assertFalse("hunter2" in draft.toString())
    }

    @Test
    fun removingADomainSendsNull() = runTest(scheduler) {
        val site = """{"cname":"example.com","build_type":"legacy","source":{"branch":"main","path":"/docs"},"https_enforced":true}"""
        val fake = FakeGitHub(scheduler, mapOf("/repos/octo/hello/pages" to site))
        val model = PagesModel(repo, fake.client)
        model.setDomain(model.pages.loaded().site!!, null)
        advanceUntilIdle()
        assertEquals(json("""{"cname":null}"""), fake.changes.single().body)
    }

    @Test
    fun namesOfSecrets() {
        listOf("TOKEN", "_A1", "").forEach { assertNull(nameProblem(it), it) }
        listOf("1TOKEN", "MY-TOKEN", "GITHUB_TOKEN", "MY TOKEN", "É").forEach { assertNotNull(nameProblem(it), it) }
    }

    @Test
    fun propertiesWithoutAValueAreListedToo() {
        val definitions = listOf(
            PropertyDefinition("team", "string"), PropertyDefinition("tags", "multi_select", allowedValues = listOf("a", "b")),
        )
        val properties = mergeProperties(listOf(PropertyValue("tags", json("""["a"]""")), PropertyValue("secret", json(""""x""""))), definitions)
        assertEquals(listOf("team" to emptyList(), "tags" to listOf("a"), "secret" to listOf("x")), properties.map { it.name to it.values })
        assertNull(properties.last().definition)
    }

    @Test
    fun propertyValuesHaveTheRightShape() {
        assertEquals(json("""["a"]"""), PropertyDefinition("tags", "multi_select").toJson(listOf("a")))
        assertEquals(json(""""a""""), PropertyDefinition("team", "single_select").toJson(listOf("a")))
        assertEquals(json("null"), PropertyDefinition("team", "string").toJson(emptyList()))
    }

    @Test
    fun refusesPrivateKeys() {
        assertTrue(isPublicKey("ssh-ed25519 AAAAC3Nz mona@example.com"))
        assertFalse(isPublicKey("-----BEGIN OPENSSH PRIVATE KEY-----\nabc\n-----END OPENSSH PRIVATE KEY-----"))
    }
}
