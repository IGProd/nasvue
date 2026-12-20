package com.igprod.solaris.core.pro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The Pro actions of one screen (docs/PRO.md, "Free and Pro"). [unlocked] on Nasvue Pro, during its free trial
 * ([TRIAL_DAYS]), and in debug builds while the owner tests ([proForTesting]); [owned] only on Nasvue Pro. On the
 * free plan an action opens the Pro page instead, and its control may show the crown (SheetAction.pro).
 */
@Stable
class ProGate internal constructor(val unlocked: Boolean, val owned: Boolean, private val store: ProStore) {

    /** Runs [action] on Pro; on the free plan, opens the Pro page instead. */
    operator fun invoke(action: () -> Unit) {
        if (unlocked) action() else store.ask()
    }
}

/**
 * [inDemo] false where the demo NAS must open nothing: the list of saved NAS, where a second NAS is Pro and the demo
 * would otherwise add one for free.
 */
@Composable
fun rememberProGate(inDemo: Boolean = true): ProGate {
    val store = ProStore.get(LocalContext.current)
    val state by store.state.collectAsStateWithLifecycle()
    val owned = state.plan == Plan.Pro
    val trial = state.plan == Plan.Trial
    val demo by proInDemo.collectAsStateWithLifecycle()
    val open = demo && inDemo
    return remember(store, owned, trial, open) { ProGate(owned || trial || open || proForTesting, owned, store) }
}

/**
 * True while the app shows the demo NAS (the app sets it): every Pro feature opens there, since nothing in it is real
 * and Google's reviewers buy nothing.
 */
val proInDemo = MutableStateFlow(false)

/**
 * Debug builds open every Pro feature, so they can be tested on a phone. Release builds never do: the field is false there (core/pro/build.gradle.kts).
 */
internal val proForTesting: Boolean get() = BuildConfig.PRO_FOR_TESTING
