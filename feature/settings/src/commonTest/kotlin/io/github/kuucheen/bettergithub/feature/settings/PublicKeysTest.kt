package io.github.kuucheen.bettergithub.feature.settings

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

internal const val SSH_KEY = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIOCqJxPqdlNExYFZRIVhmHz+EggQnqwxsPjcmWXqw5+n mona@laptop"

class PublicKeysTest {
    private val gpgKey = "-----BEGIN PGP PUBLIC KEY BLOCK-----\n\nmDMEZ\n-----END PGP PUBLIC KEY BLOCK-----\n"

    @Test
    fun acceptsPublicKeys() {
        assertNull(publicKeyProblem(KeyKind.Authentication, "$SSH_KEY\n"))
        assertNull(publicKeyProblem(KeyKind.Signing, SSH_KEY.substringBeforeLast(' ')))
        assertNull(publicKeyProblem(KeyKind.Gpg, gpgKey))
    }

    @Test
    fun neverSendsPrivateKeys() {
        KeyKind.entries.forEach { kind ->
            assertContains(assertNotNull(publicKeyProblem(kind, "-----BEGIN OPENSSH PRIVATE KEY-----\nb3Blb")), "private key")
            assertContains(assertNotNull(publicKeyProblem(kind, "-----BEGIN PGP PRIVATE KEY BLOCK-----\nlFgE")), "private key")
        }
    }

    @Test
    fun recognizesDamagedKeys() {
        assertNotNull(publicKeyProblem(KeyKind.Authentication, ""))
        assertNotNull(publicKeyProblem(KeyKind.Authentication, "ssh-ed25519"))
        assertNotNull(publicKeyProblem(KeyKind.Authentication, "ssh-ed25519 AAAA mona@laptop"))
        assertNotNull(publicKeyProblem(KeyKind.Authentication, SSH_KEY.replace("ssh-ed25519 ", "ssh-rsa ")))
        assertNotNull(publicKeyProblem(KeyKind.Authentication, "$SSH_KEY\n$SSH_KEY"))
        assertNotNull(publicKeyProblem(KeyKind.Authentication, gpgKey))
        assertNotNull(publicKeyProblem(KeyKind.Gpg, gpgKey.substringBefore("-----END")))
        assertContains(assertNotNull(publicKeyProblem(KeyKind.Signing, "ssh-dss AAAA")), "DSA")
    }

    @Test
    fun computesTheFingerprintOfSshKeygen() {
        assertEquals("SHA256:5Sk6p/dK6uYIdb49wxmkLs/ZxYQQeZ594h5NoOL1kYQ", sshFingerprint(SSH_KEY))
        assertEquals("mona@laptop", sshKeyComment(SSH_KEY))
    }
}
