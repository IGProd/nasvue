package com.igprod.solaris.feature.home

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The Quick actions Home shows, as the owner picked them (users add more shortcuts). */
object QuickShortcuts {
    private const val PREFS = "home"
    private const val KEY = "quick"

    /** Most a user can pick; More always follows them. */
    const val MAX = 8

    /** Before the owner picks: the first three of these the NAS has. */
    internal val Default = listOf(QuickAction.Files, QuickAction.Docker, QuickAction.Backup, QuickAction.Storage, QuickAction.Security)

    /** Every place the owner can pick, in the order the editor lists them. */
    internal val Choices: List<QuickAction> get() = QuickAction.entries.filter { it != QuickAction.More }

    @Volatile
    private var state: MutableStateFlow<List<QuickAction>?>? = null

    /** The owner's picks, in order; null until they pick, and Home then shows the default. */
    fun picked(context: Context): StateFlow<List<QuickAction>?> = flow(context).asStateFlow()

    fun save(context: Context, actions: List<QuickAction>) {
        val kept = actions.filter { it != QuickAction.More }.distinct().take(MAX)
        prefs(context).edit { putString(KEY, kept.joinToString(",") { it.name }) }
        flow(context).value = kept
    }

    private fun flow(context: Context): MutableStateFlow<List<QuickAction>?> = state ?: synchronized(this) {
        state ?: MutableStateFlow(read(context)).also { state = it }
    }

    private fun read(context: Context): List<QuickAction>? =
        prefs(context).getString(KEY, null)?.let(::decodeQuick)

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** The saved picks: names this version does not know are dropped. */
internal fun decodeQuick(text: String): List<QuickAction> =
    text.split(',').mapNotNull { name -> QuickAction.entries.firstOrNull { it.name == name.trim() && it != QuickAction.More } }
