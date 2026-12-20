package com.igprod.solaris.feature.settings.alerts

import android.content.Context
import androidx.core.content.edit
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.deleteWebhook
import com.igprod.solaris.core.dsm.webhooks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Instant alerts went away in 0.4.1: DSM posted its notifications to a relay of ours, and the
 * app now talks only to the NAS, and to Google Play for Pro and updates. Where the owner had turned them on, the NAS
 * still keeps the webhook an earlier version added (DSM Control Panel > Notification > Webhooks). The first start
 * that reaches that NAS removes it, then forgets it; a NAS out of reach keeps it until a later start.
 */
object OldPush {
    // What the earlier versions kept: the webhook's profile ID and the Firebase installation ID, per NAS.
    private const val PREFS = "push"
    private const val HOOK = "hook_"
    private const val INSTALLATION = "fid_"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Removes the webhook an earlier version added to the NAS in use, if any. */
    fun cleanUp(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.all.isEmpty()) return
        val repository = NasRepository.get(app)
        val nasId = repository.saved.value?.id ?: return
        val profileId = prefs.getInt(HOOK + nasId, -1).takeIf { it >= 0 } ?: return
        scope.launch {
            attempt {
                repository.withClient { client ->
                    // Already removed in DSM: nothing to do there.
                    if (client.webhooks().any { it.profileId == profileId }) client.deleteWebhook(profileId)
                }
            }.onSuccess {
                prefs.edit {
                    remove(HOOK + nasId)
                    remove(INSTALLATION + nasId)
                }
            }
        }
    }
}
