package com.igprod.solaris

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * View models that belong to one part of the app rather than to the whole activity: the screens of
 * one NAS (another NAS starts with fresh screens, never the figures of the one before), or one run
 * of the onboarding. Each group holds the store of one key at a time; a new key clears the store of
 * the key before. They outlive a rotation, as the activity's own do.
 */
internal class ScopedStores : ViewModel() {
    private val keys = mutableMapOf<String, String>()
    private val stores = mutableMapOf<String, ViewModelStore>()

    fun get(group: String, key: String): ViewModelStore {
        if (keys[group] != key) {
            stores.remove(group)?.clear()
            keys[group] = key
        }
        return stores.getOrPut(group) { ViewModelStore() }
    }

    /** Clears the store of [key] in [group], unless the group has moved to another key since. */
    fun clear(group: String, key: String) {
        if (keys[group] != key) return
        keys.remove(group)
        stores.remove(group)?.clear()
    }

    override fun onCleared() {
        stores.values.forEach(ViewModelStore::clear)
        stores.clear()
        keys.clear()
    }
}

/**
 * Gives [content] the view models of [key] in [group] (see [ScopedStores]). With [clearWhenGone]
 * they end as soon as [content] leaves the screen, a rotation aside: the onboarding's form, password
 * included, lives no longer than its pages.
 */
@Composable
internal fun ScopedViewModels(group: String, key: String, clearWhenGone: Boolean = false, content: @Composable () -> Unit) {
    val activity = LocalActivity.current as ComponentActivity
    val stores: ScopedStores = viewModel(activity)
    val owner = remember(group, key) {
        val store = stores.get(group, key)
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = store
        }
    }
    DisposableEffect(owner) {
        onDispose { if (clearWhenGone && !activity.isChangingConfigurations) stores.clear(group, key) }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
}
