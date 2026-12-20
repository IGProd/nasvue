package com.igprod.solaris.core.dsm

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.sin
import kotlin.random.Random

/**
 * The demo NAS: Nasvue with sample data and no NAS, for people who have none at hand and for Google Play's review.
 * A NAS saved at [endpoint] never touches the network: [DsmClient] answers each call
 * from the samples in `src/main/resources/demo/`, one file per call named `<api>.<method>.json` and holding the
 * `data` DSM would send (an answer whose `data` is a list goes there as `{"list_data": [...]}`, as [dataObject]
 * reads it).
 * A change answers as done and changes nothing; a read without a sample fails as an API the NAS lacks, so its page
 * says that. Synology Photos answers from its own small library, pictures included ([DemoPhotos]).
 */
object DemoNas {
    /** A name that never resolves: `.invalid` stays out of DNS (RFC 2606). */
    const val HOST = "demo.nasvue.invalid"

    /** The demo's host before the app became Nasvue (7 Dec 2026): a demo saved then stays the demo. */
    const val OLD_HOST = "demo.nasdeck.invalid"
    const val ACCOUNT = "demo"
    const val PASSWORD = "demo"

    val endpoint = DsmEndpoint(HOST, DsmEndpoint.DEFAULT_HTTPS_PORT, https = true)

    /** Every API in every version, except those [lacks]: the samples decide what each page shows. */
    internal val apis: Map<String, DsmApi> = object : AbstractMap<String, DsmApi>() {
        override val entries: Set<Map.Entry<String, DsmApi>> = emptySet()

        override fun get(key: String): DsmApi? = if (lacks(key)) null else DsmApi(key, "entry.cgi", 1, MAX_VERSION, jsonRequests = false)

        override fun containsKey(key: String): Boolean = !lacks(key)
    }

    /** The demo's photos show no people (no People page) and it has no Shared Space ([DemoPhotos]). */
    private fun lacks(api: String): Boolean = api == "SYNO.Foto.Browse.Person" || api.startsWith("SYNO.FotoTeam.")

    /** The `data` of the call in [form] (its "api" and "method"), as [DsmClient] reads it from a NAS. */
    internal fun data(form: Map<String, String>): JSONObject {
        val api = form["api"].orEmpty()
        val method = form["method"].orEmpty()
        return when {
            api == "SYNO.API.Auth" && method == "login" -> JSONObject().put("sid", SESSION).put("synotoken", SESSION)
            api == "SYNO.Entry.Request" -> compound(JSONArray(form["compound"] ?: "[]"))
            api == "SYNO.Core.System.Utilization" && form["type"] == "history" -> history()
            api == "SYNO.Core.System.Utilization" -> moving(sample(api, method) ?: JSONObject())
            api == SEARCH && method == "start" -> {
                searchWords = form["pattern"].orEmpty().trim('*', ' ')
                JSONObject().put("taskid", "demo-search")
            }
            api == SEARCH && method == "list" -> found(sample(api, method) ?: JSONObject())
            api == TWO_FACTOR && method == "list" -> twoFactorList(sample(api, method) ?: JSONObject(), form["type"].orEmpty().trim('"'))
            else -> DemoPhotos.data(api, method, form) ?: sample(api, method) ?: if (isRead(method)) throw DsmError.Unsupported(api) else JSONObject()
        }
    }

    /** One sample holds DSM's two 2-factor lists: each entry names the list ([type], accounts or groups) it is in. */
    private fun twoFactorList(sample: JSONObject, type: String): JSONObject {
        val all = sample.optJSONArray("data") ?: JSONArray()
        val kept = JSONArray()
        for (i in 0 until all.length()) all.optJSONObject(i)?.takeIf { it.optString("type") == type }?.let { kept.put(it) }
        return sample.put("data", kept).put("total", kept.length())
    }

    /** The words of the demo's last search: its list holds the sample's entries whose names have them. */
    @Volatile
    private var searchWords = ""

    private fun found(sample: JSONObject): JSONObject {
        val all = sample.optJSONArray("files") ?: JSONArray()
        val files = JSONArray()
        for (i in 0 until all.length()) {
            val file = all.optJSONObject(i) ?: continue
            if (file.optString("name").contains(searchWords, ignoreCase = true)) files.put(file)
        }
        return sample.put("files", files).put("total", files.length()).put("finished", true)
    }

    /**
     * The file the call in [form] answers with: a demo photo's picture, or a text file of `src/main/resources/demo/files/`
     * downloaded by name (each folder of the demo lists the same files); the demo NAS has no other files to send.
     */
    internal fun file(form: Map<String, String>): ByteArray {
        val api = form["api"].orEmpty()
        if (api == "SYNO.FileStation.Download") {
            val name = form["path"].orEmpty().substringAfterLast('/')
            return DemoNas::class.java.getResourceAsStream("/demo/files/$name")?.use { it.readBytes() } ?: throw DsmError.Unsupported(api)
        }
        return DemoPhotos.picture(api, form["method"].orEmpty(), form) ?: throw DsmError.Unsupported(api)
    }

    /** The answer of SYNO.Entry.Request for [calls], each answered as [data] answers it alone. */
    private fun compound(calls: JSONArray): JSONObject {
        val results = JSONArray()
        for (i in 0 until calls.length()) {
            val call = calls.optJSONObject(i) ?: JSONObject()
            val api = call.optString("api")
            val method = call.optString("method")
            val answer = JSONObject().put("api", api).put("method", method).put("version", call.optInt("version"))
            val data = sample(api, method) ?: if (isRead(method)) null else JSONObject()
            if (data != null) {
                answer.put("success", true).put("data", data)
            } else {
                answer.put("success", false).put("error", JSONObject().put("code", NO_SUCH_API))
            }
            results.put(answer)
        }
        return JSONObject().put("has_fail", false).put("result", results)
    }

    /** Live readings that move a little at each read, as a NAS's do. */
    private fun moving(usage: JSONObject): JSONObject {
        usage.optJSONObject("cpu")?.put("user_load", 8 + Random.nextInt(14))?.put("system_load", 2 + Random.nextInt(5))
        usage.optJSONObject("memory")?.put("real_usage", 35 + Random.nextInt(5))
        val network = usage.optJSONArray("network") ?: JSONArray()
        for (i in 0 until network.length()) {
            network.optJSONObject(i)?.put("rx", 200_000 + Random.nextInt(900_000))?.put("tx", 20_000 + Random.nextInt(120_000))
        }
        return usage.put("time", System.currentTimeMillis() / 1_000)
    }

    /** An hour of CPU, memory and network readings, a point a minute, for Monitor's history. */
    private fun history(): JSONObject {
        val points = 0 until HISTORY_POINTS
        fun line(value: (Int) -> Double) = JSONArray(points.map { value(it) })
        val cpu = JSONObject()
            .put("user_load", line { 10 + 6 * sin(it / 6.0) + Random.nextDouble(3.0) })
            .put("system_load", line { 3 + Random.nextDouble(2.0) })
            .put("other_load", line { 0.0 })
        val network = JSONObject()
            .put("rx", line { 300_000 + 250_000 * sin(it / 5.0) * sin(it / 5.0) + Random.nextDouble(50_000.0) })
            .put("tx", line { 40_000 + 30_000 * sin(it / 7.0) * sin(it / 7.0) + Random.nextDouble(10_000.0) })
        return JSONObject()
            .put("data_size", HISTORY_POINTS)
            .put("time", System.currentTimeMillis() / 1_000)
            .put("interval", 60)
            .put("cpu", cpu)
            .put("memory", JSONObject().put("real_usage", line { 36 + 2 * sin(it / 10.0) }))
            .put("network", JSONArray().put(network))
    }

    /** The sample of [api]'s [method], its dates moved to today ([DemoDates]). */
    private fun sample(api: String, method: String): JSONObject? =
        DemoNas::class.java.getResourceAsStream("/demo/$api.$method.json")?.bufferedReader()?.use { JSONObject(it.readText()) }
            ?.also { DemoDates.shift(it, DemoDates.daysSinceWritten()) }

    /** Reads have these method names; any other method changes something. */
    private fun isRead(method: String): Boolean = READS.containsMatchIn(method)

    private val READS = Regex("^(get|list|load|info|query|check|status|search|count|browse|read|detail|enum)", RegexOption.IGNORE_CASE)
    private const val SESSION = "demo"
    private const val MAX_VERSION = 99
    private const val NO_SUCH_API = 102
    private const val HISTORY_POINTS = 60
}
