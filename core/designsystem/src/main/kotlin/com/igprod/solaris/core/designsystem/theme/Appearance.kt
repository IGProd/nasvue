package com.igprod.solaris.core.designsystem.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Light, dark, or as the phone is set. */
enum class ThemeChoice { System, Light, Dark }

/**
 * The size the owner picks for text, icons and spacing, in percent of the designed size, one
 * [SIZE_STEP] per tap of − or + (Settings > Appearance). The default is a little under the designed
 * size: the owner found the app a little big (3 Dec 2026).
 */
const val SIZE_STEP = 5
const val SIZE_MIN = 80
const val SIZE_MAX = 120
const val DEFAULT_SIZE = 95

/**
 * The narrowest page, in dp at the chosen size, the cards are laid out for. A bigger size would push
 * their contents out of them, so [largestSize] stops before it.
 */
private const val LAYOUT_MIN_WIDTH_DP = 360

/** The phone's own text size counts up to this share: past it, text would leave the cards. */
const val MAX_FONT_SCALE = 1.15f

/** The largest size, in percent, that keeps every card's layout on a screen [screenWidthDp] wide. */
fun largestSize(screenWidthDp: Int): Int =
    (screenWidthDp * 100 / LAYOUT_MIN_WIDTH_DP / SIZE_STEP * SIZE_STEP).coerceIn(DEFAULT_SIZE, SIZE_MAX)

/** [largestSize] of the screen in use, given by the activity. */
val LocalLargestSize = staticCompositionLocalOf { SIZE_MAX }

/** The look the owner picked in Settings > Appearance. */
data class Appearance(val theme: ThemeChoice = ThemeChoice.System, val size: Int = DEFAULT_SIZE) {
    /** The share of the designed size to draw at on a screen [screenWidthDp] wide. */
    fun scale(screenWidthDp: Int): Float = size.coerceIn(SIZE_MIN, largestSize(screenWidthDp)) / 100f
}

/** The look kept on the phone, read once, then shared as a flow. */
object AppearanceStore {
    private const val FILE = "appearance"
    private const val THEME = "theme"
    private const val SIZE = "size_percent"

    /** Until 4 Dec 2026 the size was kept as a place in [OldSizes]. */
    private const val OLD_SIZE = "size"
    private val OldSizes = listOf(85, 90, 95, 100, 110)

    private val current = MutableStateFlow(Appearance())
    private var loaded = false

    fun appearance(context: Context): StateFlow<Appearance> {
        if (!loaded) {
            loaded = true
            val prefs = prefs(context)
            val size = when {
                prefs.contains(SIZE) -> prefs.getInt(SIZE, DEFAULT_SIZE)
                prefs.contains(OLD_SIZE) -> OldSizes.getOrElse(prefs.getInt(OLD_SIZE, -1)) { DEFAULT_SIZE }
                else -> DEFAULT_SIZE
            }
            current.value = Appearance(
                theme = ThemeChoice.entries.firstOrNull { it.name == prefs.getString(THEME, null) } ?: ThemeChoice.System,
                size = size.coerceIn(SIZE_MIN, SIZE_MAX),
            )
        }
        return current.asStateFlow()
    }

    fun save(context: Context, appearance: Appearance) {
        prefs(context).edit()
            .putString(THEME, appearance.theme.name)
            .putInt(SIZE, appearance.size.coerceIn(SIZE_MIN, SIZE_MAX))
            .remove(OLD_SIZE)
            .apply()
        current.value = appearance
    }

    private fun prefs(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
