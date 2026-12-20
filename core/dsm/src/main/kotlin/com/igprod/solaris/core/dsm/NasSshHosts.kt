package com.igprod.solaris.core.dsm

import android.content.Context

/**
 * The SSH keys the owner trusted in the terminal, kept like OpenSSH's known_hosts: one entry per saved NAS, address
 * and port. They live here, next to the rest of what the phone keeps of each NAS, so that removing a NAS forgets
 * them too.
 */
object NasSshHosts {
    /** The terminal's file of trusted keys. */
    const val FILE = "ssh_hosts"

    /** One entry per saved NAS, address and port: a NAS reached at two addresses has two keys to trust. */
    fun place(nasId: String, host: String, port: Int): String = "$nasId|$host|$port"

    /** Forgets every key trusted for the saved NAS [nasId]. */
    fun forget(context: Context, nasId: String) = remove(context) { placesOf(nasId, it) }

    /**
     * Forgets the keys of every NAS that is not in [savedIds]: those that versions before 0.4.2 left behind when a
     * NAS was removed.
     */
    fun keepOnly(context: Context, savedIds: Collection<String>) = remove(context) { placesNotOf(savedIds, it) }

    private fun remove(context: Context, which: (Collection<String>) -> List<String>) {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val gone = which(prefs.all.keys)
        if (gone.isEmpty()) return
        val editor = prefs.edit()
        gone.forEach(editor::remove)
        editor.apply()
    }

    /** The entries of [places] that belong to the saved NAS [nasId]. */
    internal fun placesOf(nasId: String, places: Collection<String>): List<String> =
        places.filter { it.startsWith("$nasId|") }

    /** The entries of [places] whose NAS is not in [savedIds]. */
    internal fun placesNotOf(savedIds: Collection<String>, places: Collection<String>): List<String> =
        places.filter { it.substringBefore('|') !in savedIds }
}
