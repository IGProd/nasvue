package com.igprod.solaris.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.igprod.solaris.core.dsm.NasRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Debug builds only. Reads one DSM API through the app's signed-in session and writes the answer to
 * `files/debug/<out>.json`, so screens are built on real answers:
 *
 * ```
 * adb shell am broadcast -n com.igprod.solaris/.debug.DsmCallReceiver \
 *     --es api SYNO.Core.System.Utilization --es method get --ei version 1 --es params '{}' --es out usage
 * adb shell run-as com.igprod.solaris cat files/debug/usage.json
 * ```
 *
 * Only read-shaped methods pass (get, list, info, load, status, query…): a broadcast never changes
 * anything on the NAS.
 */
class DsmCallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val api = intent.getStringExtra("api") ?: return
        val method = intent.getStringExtra("method") ?: return
        val version = intent.getIntExtra("version", 1)
        val name = intent.getStringExtra("out")?.filter { it.isLetterOrDigit() || it == '_' }?.ifEmpty { null } ?: "last"
        val file = File(context.filesDir, "debug/$name.json").apply { parentFile?.mkdirs() }
        if (!ReadMethod.matches(method)) {
            file.writeText(JSONObject().put("refused", "$method is not a read method").toString())
            return
        }
        val params = runCatching { JSONObject(intent.getStringExtra("params") ?: "{}") }.getOrElse { JSONObject() }
        // `--ei repeat N --ei gap MS`: N calls MS apart, to see how often DSM renews an answer.
        val repeat = intent.getIntExtra("repeat", 1).coerceIn(1, MAX_REPEAT)
        val gap = intent.getIntExtra("gap", 1_000).coerceIn(100, 5_000).toLong()
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val text = try {
                val repository = NasRepository.get(context)
                if (repeat == 1) {
                    repository.withClient { it.call(api, method, version, params.toMap()) }.toString(2)
                } else {
                    val calls = JSONArray()
                    repeat(repeat) { index ->
                        if (index > 0) delay(gap)
                        val answer = repository.withClient { it.call(api, method, version, params.toMap()) }
                        calls.put(JSONObject().put("phoneMs", SystemClock.elapsedRealtime()).put("answer", answer))
                    }
                    calls.toString(2)
                }
            } catch (e: Exception) {
                JSONObject().put("error", "${e::class.simpleName}: ${e.message}").toString()
            }
            file.writeText(text)
            pending.finish()
        }
    }

    private fun JSONObject.toMap(): Map<String, Any?> = keys().asSequence().associateWith { key ->
        when (val value = get(key)) {
            is JSONArray -> (0 until value.length()).map { value.get(it) }
            JSONObject.NULL -> null
            else -> value
        }
    }

    private companion object {
        /** get, list, info, load, status, query, read and their variants (get_info, list_share, getinfo…). */
        val ReadMethod = Regex("^(get|list|info|load|status|query|read)([_A-Za-z].*)?$")

        /** A broadcast may run about a minute: 40 calls a second apart stay well inside. */
        const val MAX_REPEAT = 40
    }
}
