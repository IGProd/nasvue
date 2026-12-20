package com.igprod.solaris.feature.terminal

import android.content.Context
import androidx.core.content.edit
import com.igprod.solaris.core.dsm.NasSshHosts
import org.connectbot.sshlib.HostKeyVerifier
import org.connectbot.sshlib.KeyFingerprint
import org.connectbot.sshlib.PublicKey

/** What the owner is asked about a NAS's SSH key: the first time it is seen, or when it [changed]. */
data class HostKeyCheck(val type: String, val fingerprint: String, val changed: Boolean)

/**
 * The SSH key each NAS showed when the owner trusted it, kept on the phone like OpenSSH's known_hosts:
 * the same key connects at once; a new or a changed key asks the owner first ([AskingVerifier]).
 */
internal class HostKeys(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun known(place: String): String? = prefs.getString(place, null)

    fun trust(place: String, key: PublicKey) = prefs.edit { putString(place, keyText(key)) }

    companion object {
        // The file is NasSshHosts', which forgets a NAS's keys when the NAS is removed.
        private const val PREFS = NasSshHosts.FILE

        /** One entry per saved NAS, address and port: a NAS reached at two addresses has two keys to trust. */
        fun place(nasId: String, host: String, port: Int): String = NasSshHosts.place(nasId, host, port)
    }
}

/** A key as [HostKeys] keeps it: its type, then its wire bytes in hex. */
internal fun keyText(key: PublicKey): String =
    key.type + " " + key.encoded.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

/**
 * Trusts the key [known] holds and asks [ask] about any other one; a key the owner trusts goes to [keep].
 * A refused key ends the connection before the password is sent.
 */
internal class AskingVerifier(
    private val known: String?,
    private val ask: suspend (HostKeyCheck) -> Boolean,
    private val keep: (PublicKey) -> Unit,
) : HostKeyVerifier {
    override suspend fun verify(key: PublicKey): Boolean {
        if (keyText(key) == known) return true
        val trusted = ask(HostKeyCheck(key.type, KeyFingerprint.sha256(key.encoded), changed = known != null))
        if (trusted) keep(key)
        return trusted
    }
}
