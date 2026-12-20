package com.igprod.solaris.core.dsm

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SshServiceTest {

    @Test
    fun readsDsmsTerminalPage() {
        // SYNO.Core.Terminal "get" v3, as DSM 7.2 answers it.
        val answer = JSONObject(
            """{"enable_ssh": true, "enable_telnet": false, "forbid_console": false, "ssh_port": 2222,
               "ssh_cipher": ["aes128-ctr"], "ssh_kex": ["curve25519-sha256"], "ssh_mac": ["hmac-sha2-256"]}""",
        )
        assertEquals(SshService(enabled = true, port = 2222), sshServiceOf(answer.plainValues()))
    }

    @Test
    fun oldAnswersAndOddValuesFallBackToPort22() {
        // Version 1 has no port; some DSM builds send flags and numbers as text.
        assertEquals(SshService(enabled = false, port = DEFAULT_SSH_PORT), sshServiceOf(mapOf("enable_ssh" to false)))
        assertEquals(SshService(enabled = true, port = 22022), sshServiceOf(mapOf("enable_ssh" to "true", "ssh_port" to " 22022 ")))
        assertEquals(DEFAULT_SSH_PORT, sshServiceOf(mapOf("enable_ssh" to 1, "ssh_port" to 70000)).port)
        assertFalse(sshServiceOf(emptyMap()).enabled)
    }

    @Test
    fun theSignInNeverPrintsItsPassword() {
        val login = ShellLogin("id-1", "Home NAS", "nas.example.invalid", "admin", "s3cret!")
        assertFalse("s3cret!" in login.toString())
    }
}
