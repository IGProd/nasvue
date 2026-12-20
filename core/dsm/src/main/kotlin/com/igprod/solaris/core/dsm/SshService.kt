package com.igprod.solaris.core.dsm

/*
 * Control Panel > Terminal & SNMP > Terminal (SYNO.Core.Terminal): DSM's SSH service. "get" answers
 * enable_ssh, ssh_port (version 2 and later), enable_telnet and the SSH algorithms; DSM's page saves
 * enable_telnet, enable_ssh and ssh_port together with "set" (admin_center.js, DSM 7.2, 4 Dec 2026).
 */
private const val TERMINAL = "SYNO.Core.Terminal"
private val TerminalForm = setOf("enable_telnet", "enable_ssh", "ssh_port")

/** SSH's standard port; DSM's page lets the owner change it. */
const val DEFAULT_SSH_PORT = 22

/** DSM's SSH service: on or off, and the port it listens on. */
data class SshService(val enabled: Boolean, val port: Int)

suspend fun DsmClient.sshService(): SshService = sshServiceOf(terminalSettings())

/** Turns DSM's SSH service on or off, as DSM's page does: its port and Telnet stay as they are. */
suspend fun DsmClient.setSshService(enabled: Boolean) {
    writeSettings(TERMINAL, terminalSettings().filterKeys { it in TerminalForm }, mapOf("enable_ssh" to enabled))
}

private suspend fun DsmClient.terminalSettings(): Map<String, Any?> =
    readSettings(listOf(TERMINAL))[TERMINAL] ?: throw DsmError.Unsupported(TERMINAL)

internal fun sshServiceOf(values: Map<String, Any?>): SshService = SshService(
    enabled = when (val on = values["enable_ssh"]) {
        is Boolean -> on
        is Number -> on.toInt() != 0
        is String -> on.equals("true", ignoreCase = true) || on.equals("yes", ignoreCase = true) || on == "1"
        else -> false
    },
    port = when (val port = values["ssh_port"]) {
        is Number -> port.toInt()
        is String -> port.trim().toIntOrNull()
        else -> null
    }?.takeIf { it in 1..65535 } ?: DEFAULT_SSH_PORT,
)

/**
 * What the Terminal signs in to SSH with: the address and DSM account of the NAS in use. The password
 * leaves the encrypted store only for that sign-in, and [toString] never shows it.
 */
class ShellLogin(val nasId: String, val nasName: String, val host: String, val account: String, val password: String) {
    override fun toString(): String = "ShellLogin(nasId=$nasId)"
}
