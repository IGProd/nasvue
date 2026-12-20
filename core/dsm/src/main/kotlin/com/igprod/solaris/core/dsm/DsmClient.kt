package com.igprod.solaris.core.dsm

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException

/** One web API as SYNO.API.Info lists it. */
data class DsmApi(
    val name: String,
    val path: String,
    val minVersion: Int,
    val maxVersion: Int,
    /** The API wants every parameter value JSON encoded ("requestFormat": "JSON"). */
    val jsonRequests: Boolean,
)

/**
 * Sign-in details. [deviceId] is the token DSM returned after a 2-step verification code, so the code
 * is not asked again on this phone; [deviceName] is how the phone appears in the DSM trusted devices.
 */
data class DsmLogin(val account: String, val password: String, val deviceName: String, val deviceId: String? = null)

/** A signed-in DSM session. */
data class DsmSession(val sid: String, val synoToken: String?, val deviceId: String?)

/** One call of a [DsmClient.compound] request. */
data class DsmCall(val api: String, val method: String, val version: Int, val params: Map<String, Any?> = emptyMap())

/**
 * Speaks the DSM web API (`/webapi/query.cgi`, `/webapi/entry.cgi`) of one NAS: the same API the DSM
 * web interface uses, so it works with any Synology NAS, any port and HTTP or HTTPS.
 */
class DsmClient(val endpoint: DsmEndpoint, private val pinnedSha256: String? = null) {

    private val trust = NasTrust(pinnedSha256)

    @Volatile
    private var apis: Map<String, DsmApi>? = null

    @Volatile
    var session: DsmSession? = null
        private set

    /** The answer [apis] came from, kept with the first answer kept on the phone (see [NasAnswers]). */
    @Volatile
    private var apiInfo: JSONObject? = null

    @Volatile
    private var apiInfoKept = false

    /** Every API this NAS offers, from SYNO.API.Info (no sign-in needed). Read once per client. */
    suspend fun apis(): Map<String, DsmApi> {
        currentCoroutineContext()[ReplayAnswers]?.let { replay -> return parseApiInfo(replay.answer(API_INFO_KEY)) }
        if (endpoint.isDemo) return DemoNas.apis
        apis?.let { return it }
        val info = request(
            "query.cgi",
            mapOf("api" to "SYNO.API.Info", "version" to "1", "method" to "query", "query" to "all"),
            "SYNO.API.Info",
        )
        apiInfo = info
        return parseApiInfo(info).also { apis = it }
    }

    /** Whether the NAS offers [api] in [version]. */
    suspend fun supports(api: String, version: Int = 1): Boolean =
        apis()[api]?.let { version in it.minVersion..it.maxVersion } == true

    /**
     * Signs in. Throws [DsmError.OtpRequired] when the account uses 2-step verification: call again
     * with [otpCode]; the session then carries a device token so later sign-ins skip the code.
     */
    suspend fun login(login: DsmLogin, otpCode: String? = null): DsmSession {
        val auth = apis()["SYNO.API.Auth"] ?: throw DsmError.NotDsm("no SYNO.API.Auth")
        val params = mutableMapOf(
            "api" to auth.name,
            "version" to auth.maxVersion.coerceAtMost(MAX_AUTH_VERSION).toString(),
            "method" to "login",
            "account" to login.account,
            "passwd" to login.password,
            // The DSM web interface session: administrator APIs answer for it.
            "session" to "webui",
            "format" to "sid",
            "enable_syno_token" to "yes",
        )
        when {
            otpCode != null -> {
                params["otp_code"] = otpCode
                params["enable_device_token"] = "yes"
                params["device_name"] = login.deviceName
            }
            login.deviceId != null -> {
                params["device_id"] = login.deviceId
                params["device_name"] = login.deviceName
            }
        }
        val data = request(auth.path, params, auth.name) { code -> DsmError.auth(code) }
        val sid = data.optString("sid").ifEmpty { throw DsmError.NotDsm("no session id") }
        val deviceId = data.optString("did").ifEmpty { data.optString("device_id") }.ifEmpty { null } ?: login.deviceId
        return DsmSession(sid, data.optString("synotoken").ifEmpty { null }, deviceId).also { session = it }
    }

    /** Ends the session on the NAS; failures are ignored (the session times out anyway). */
    suspend fun logout() {
        val current = session ?: return
        session = null
        val auth = apis()["SYNO.API.Auth"] ?: return
        runCatching {
            request(
                auth.path,
                mapOf("api" to auth.name, "version" to "1", "method" to "logout", "session" to "webui", "_sid" to current.sid),
                auth.name,
            )
        }
    }

    /**
     * Calls [method] of [api] in [version] with the session and returns its `data` object. Throws
     * [DsmError.Unsupported] when the NAS does not offer that version.
     */
    suspend fun call(
        api: String,
        method: String,
        version: Int,
        params: Map<String, Any?> = emptyMap(),
        timeoutMillis: Int = READ_TIMEOUT_MS,
    ): JSONObject {
        val context = currentCoroutineContext()
        context[ReplayAnswers]?.let { replay -> return replay.answer(answerKey(api, method, version, params)) }
        val info = apis()[api]?.takeIf { version in it.minVersion..it.maxVersion } ?: throw DsmError.Unsupported(api)
        val sid = session?.sid ?: throw DsmError.SessionExpired()
        val form = mutableMapOf("api" to api, "version" to version.toString(), "method" to method, "_sid" to sid)
        params.forEach { (key, value) -> if (value != null) form[key] = encodeValue(value, info.jsonRequests) }
        val data = try {
            request(info.path, form, api, timeoutMillis)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Only DSM's refusals: an expired session or a lost link is tried again by the repository.
            if (e is DsmError.Api || e is DsmError.NotAllowed) ActionJournal.called(api, method, params, ok = false)
            throw e
        }
        ActionJournal.called(api, method, params, ok = true)
        context[KeepAnswers]?.let { keeping ->
            keeping.keep(answerKey(api, method, version, params), data)
            if (!apiInfoKept) {
                apiInfo?.let { keeping.keep(API_INFO_KEY, it) }
                apiInfoKept = apiInfo != null
            }
        }
        return data
    }

    /** The highest version of [api] this NAS offers, or null when it lacks the API. */
    suspend fun newest(api: String): Int? = apis()[api]?.maxVersion

    /**
     * Several calls in one HTTP request (SYNO.Entry.Request), the way the DSM web interface reads the
     * settings of a page: one request for the NAS instead of one per API. Each answer is its call's
     * `data`, or the error it failed with; a call of an API this NAS lacks fails with
     * [DsmError.Unsupported] and is not sent. With [stopOnError], DSM skips the calls after a failed one
     * (a step that must not run when the one before it failed).
     */
    suspend fun compound(
        calls: List<DsmCall>,
        stopOnError: Boolean = false,
        timeoutMillis: Int = READ_TIMEOUT_MS,
    ): List<Result<JSONObject>> {
        val offered = apis()
        val sent = calls.filter { call -> offered[call.api]?.let { call.version in it.minVersion..it.maxVersion } == true }
        val answers = if (sent.isEmpty()) {
            emptyList()
        } else {
            val requests = JSONArray(
                sent.map { call ->
                    JSONObject(call.params.mapValues { (_, value) -> value ?: JSONObject.NULL })
                        .put("api", call.api)
                        .put("method", call.method)
                        .put("version", call.version)
                },
            )
            val result = call(
                ENTRY_API,
                "request",
                1,
                mapOf("stop_when_error" to stopOnError, "mode" to "sequential", "compound" to requests),
                timeoutMillis,
            ).optJSONArray("result")
            sent.indices.map { result?.optJSONObject(it) }
        }
        return calls.map { call ->
            val at = sent.indexOf(call)
            if (at < 0) return@map Result.failure(DsmError.Unsupported(call.api))
            val answer = answers.getOrNull(at) ?: return@map Result.failure(DsmError.NotDsm("no answer for ${call.api}"))
            if (answer.optBoolean("success")) {
                Result.success(dataObject(answer))
            } else {
                Result.failure(DsmError.common(call.api, answer.optJSONObject("error")?.optInt("code") ?: UNKNOWN_ERROR))
            }
        }
    }

    /**
     * Sends [size] bytes of [source] to [folder] on the NAS as the file [name] (File Station). Without
     * [overwrite], DSM refuses a name that exists already (error 414); [progress] gets the bytes sent.
     */
    suspend fun upload(
        folder: String,
        name: String,
        size: Long,
        overwrite: Boolean,
        source: InputStream,
        progress: (sent: Long) -> Unit = {},
    ) {
        val info = apis()[UPLOAD_API] ?: throw DsmError.Unsupported(UPLOAD_API)
        // The fields come first and the file last, as File Station wants them; they are plain text here.
        val fields = buildList {
            add("path" to folder)
            add("create_parents" to "true")
            if (overwrite) add("overwrite" to "true")
        }
        sendFile(UPLOAD_API, "upload", info.minVersion, fields, "file", name, size, source, progress)
    }

    /**
     * Sends [size] bytes of [source] (-1 when unknown) as the file [name] in the form field [fileField] of a
     * multipart call to [method] of [api] in [version], after the plain text [fields]; returns the answer's
     * `data`. [progress] gets the bytes sent; the answer may take [answerMillis] once the file is there.
     */
    suspend fun sendFile(
        api: String,
        method: String,
        version: Int,
        fields: List<Pair<String, String>>,
        fileField: String,
        name: String,
        size: Long,
        source: InputStream,
        progress: (sent: Long) -> Unit = {},
        answerMillis: Int = TRANSFER_READ_TIMEOUT_MS,
    ): JSONObject = withContext(Dispatchers.IO) {
        val info = apis()[api] ?: throw DsmError.Unsupported(api)
        val sid = session?.sid ?: throw DsmError.SessionExpired()
        // The demo NAS takes a file as done and keeps nothing, as it does every change (DemoNas).
        if (endpoint.isDemo) return@withContext JSONObject()
        val boundary = "SolarisBoundary" + UUID.randomUUID().toString().replace("-", "")
        val head = buildString {
            fields.forEach { (key, value) ->
                append("--$boundary\r\nContent-Disposition: form-data; name=\"$key\"\r\n\r\n$value\r\n")
            }
            append("--$boundary\r\nContent-Disposition: form-data; name=\"$fileField\"; filename=\"${name.forHeader()}\"\r\n")
            append("Content-Type: application/octet-stream\r\n\r\n")
        }.toByteArray()
        val tail = "\r\n--$boundary--\r\n".toByteArray()
        val url = URL("${endpoint.baseUrl}/webapi/${info.path}?api=$api&version=$version&method=$method&_sid=${sid.urlEncoded()}")
        val connection = open(url)
        connection.readTimeout = answerMillis
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        if (size >= 0) connection.setFixedLengthStreamingMode(head.size + size + tail.size) else connection.setChunkedStreamingMode(CHUNK_BYTES)
        val text = exchange(connection) {
            connection.outputStream.use { out ->
                out.write(head)
                val buffer = ByteArray(CHUNK_BYTES)
                var sent = 0L
                while (true) {
                    ensureActive()
                    val read = source.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    sent += read
                    progress(sent)
                }
                out.write(tail)
            }
            connection.checkStatus()
            connection.inputStream.bufferedReader().use { it.readText() }
        }
        dataOf(text, api) { DsmError.common(api, it) }
    }

    /**
     * Writes the file at [path] on the NAS to [sink] (File Station) and returns its size; [progress]
     * gets the bytes received.
     */
    suspend fun download(path: String, sink: OutputStream, progress: (received: Long) -> Unit = {}): Long = withContext(Dispatchers.IO) {
        val info = apis()[DOWNLOAD_API]?.takeIf { DOWNLOAD_VERSION in it.minVersion..it.maxVersion }
            ?: throw DsmError.Unsupported(DOWNLOAD_API)
        val sid = session?.sid ?: throw DsmError.SessionExpired()
        val params = mapOf(
            "api" to DOWNLOAD_API,
            "version" to DOWNLOAD_VERSION.toString(),
            "method" to "download",
            "mode" to encodeValue("download", info.jsonRequests),
            "path" to encodeValue(listOf(path), info.jsonRequests),
            "_sid" to sid,
        )
        if (endpoint.isDemo) {
            val file = DemoNas.file(params)
            sink.write(file)
            progress(file.size.toLong())
            return@withContext file.size.toLong()
        }
        val connection = open(URL("${endpoint.baseUrl}/webapi/${info.path}"))
        connection.readTimeout = TRANSFER_READ_TIMEOUT_MS
        connection.setRequestProperty("Content-Type", FORM)
        exchange(connection) {
            connection.outputStream.use { it.write(formOf(params)) }
            connection.checkStatus()
            // A refusal comes back as a JSON answer instead of the file.
            if (connection.contentType.orEmpty().startsWith("application/json")) {
                dataOf(connection.inputStream.bufferedReader().use { it.readText() }, DOWNLOAD_API) { DsmError.common(DOWNLOAD_API, it) }
                throw DsmError.NotDsm("no file in the answer")
            }
            connection.inputStream.use { input ->
                val buffer = ByteArray(CHUNK_BYTES)
                var received = 0L
                while (true) {
                    ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    sink.write(buffer, 0, read)
                    received += read
                    progress(received)
                }
                received
            }
        }
    }

    /**
     * Writes the file an API answers with ([api]'s [method] in [version]: a picture or an original of Synology Photos)
     * to [sink] and returns its size; [progress] gets the bytes received. A refusal comes back as DSM's error.
     */
    suspend fun fetch(
        api: String,
        method: String,
        version: Int,
        params: Map<String, Any?>,
        sink: OutputStream,
        progress: (received: Long) -> Unit = {},
    ): Long = withContext(Dispatchers.IO) {
        val info = apis()[api]?.takeIf { version in it.minVersion..it.maxVersion } ?: throw DsmError.Unsupported(api)
        val sid = session?.sid ?: throw DsmError.SessionExpired()
        val form = mutableMapOf("api" to api, "version" to version.toString(), "method" to method, "_sid" to sid)
        params.forEach { (key, value) -> if (value != null) form[key] = encodeValue(value, info.jsonRequests) }
        if (endpoint.isDemo) {
            val file = DemoNas.file(form)
            sink.write(file)
            progress(file.size.toLong())
            return@withContext file.size.toLong()
        }
        val connection = open(URL("${endpoint.baseUrl}/webapi/${info.path}"))
        connection.readTimeout = TRANSFER_READ_TIMEOUT_MS
        connection.setRequestProperty("Content-Type", FORM)
        exchange(connection) {
            connection.outputStream.use { it.write(formOf(form)) }
            connection.checkStatus()
            if (connection.contentType.orEmpty().startsWith("application/json")) {
                dataOf(connection.inputStream.bufferedReader().use { it.readText() }, api) { DsmError.common(api, it) }
                throw DsmError.NotDsm("no file in the answer")
            }
            connection.inputStream.use { input ->
                val buffer = ByteArray(CHUNK_BYTES)
                var received = 0L
                while (true) {
                    ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    sink.write(buffer, 0, read)
                    received += read
                    progress(received)
                }
                received
            }
        }
    }

    /**
     * A text file of DSM's own web pages, such as the texts of one of its apps
     * (`webman/modules/SecurityScan/texts/enu/strings`). DSM serves these to its pages without a session.
     */
    suspend fun webText(path: String): String {
        val key = "web|$path"
        val context = currentCoroutineContext()
        context[ReplayAnswers]?.let { replay -> return replay.answer(key).getString("text") }
        val text = withContext(Dispatchers.IO) {
            val connection = open(URL("${endpoint.baseUrl}/${path.trimStart('/')}"))
            connection.requestMethod = "GET"
            connection.doOutput = false
            exchange(connection) {
                connection.checkStatus()
                connection.inputStream.bufferedReader().use { it.readText() }
            }
        }
        context[KeepAnswers]?.keep(key, JSONObject().put("text", text))
        return text
    }

    private suspend fun request(
        path: String,
        params: Map<String, String>,
        api: String,
        timeoutMillis: Int = READ_TIMEOUT_MS,
        errors: (Int) -> DsmError = { DsmError.common(api, it) },
    ): JSONObject = withContext(Dispatchers.IO) {
        if (endpoint.isDemo) DemoNas.data(params) else dataOf(post(URL("${endpoint.baseUrl}/webapi/$path"), params, timeoutMillis), api, errors)
    }

    /** The `data` of a DSM answer, or the error its code stands for. */
    private fun dataOf(text: String, api: String, errors: (Int) -> DsmError): JSONObject {
        val json = try {
            JSONObject(text)
        } catch (_: JSONException) {
            throw DsmError.NotDsm("answer is not JSON")
        }
        if (!json.optBoolean("success")) {
            val error = json.optJSONObject("error")
            val failure = errors(error?.optInt("code") ?: UNKNOWN_ERROR)
            val details = error?.optJSONObject("errors")
            throw if (failure is DsmError.Api && details != null) DsmError.Api(failure.api, failure.code, details.toString()) else failure
        }
        return dataObject(json)
    }

    private fun post(url: URL, params: Map<String, String>, timeoutMillis: Int): String {
        val connection = open(url)
        connection.readTimeout = timeoutMillis
        connection.setRequestProperty("Content-Type", FORM)
        // An answer read to its end goes back to the pool: the next request reuses the connection
        // (HTTP keep-alive), so the NAS does not open a TLS session for each live reading.
        return exchange(connection) {
            connection.outputStream.use { it.write(formOf(params)) }
            connection.checkStatus()
            connection.inputStream.bufferedReader().use { it.readText() }
        }
    }

    /** A POST to [url] with the NAS's trust, the timeouts and the session's token; nothing sent yet. */
    private fun open(url: URL): HttpURLConnection {
        // The demo NAS answers its files before this, and has no others to send (DemoNas).
        if (endpoint.isDemo) throw DsmError.Unsupported(DemoNas.HOST)
        val connection = try {
            url.openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw DsmError.Unreachable(e)
        }
        if (connection is HttpsURLConnection) {
            connection.sslSocketFactory = trust.socketFactory
            connection.hostnameVerifier = trust.hostnameVerifier
        }
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.instanceFollowRedirects = false
        connection.requestMethod = "POST"
        connection.doOutput = true
        session?.let { signedIn ->
            signedIn.synoToken?.let { connection.setRequestProperty("X-SYNO-TOKEN", it) }
            // The session as DSM's own pages send it too: Synology Photos' pictures and originals want the cookie.
            connection.setRequestProperty("Cookie", "id=${signedIn.sid}")
        }
        return connection
    }

    /** Runs [block] on [connection]; a failure closes the connection and comes out as a [DsmError]. */
    private inline fun <T> exchange(connection: HttpURLConnection, block: () -> T): T = try {
        block()
    } catch (e: SSLException) {
        connection.disconnect()
        throw tlsError(e)
    } catch (e: DsmError) {
        connection.disconnect()
        throw e
    } catch (e: IOException) {
        connection.disconnect()
        throw DsmError.Unreachable(e)
    } catch (e: Throwable) {
        connection.disconnect()
        throw e
    }

    private fun HttpURLConnection.checkStatus() {
        val code = responseCode
        if (code in 300..399) throw redirect(getHeaderField("Location"))
        if (code != HttpURLConnection.HTTP_OK) throw DsmError.NotDsm("HTTP $code")
    }

    private fun redirect(location: String?): DsmError {
        val target = location?.let { runCatching { URI(it) }.getOrNull() }
        return if (target?.scheme == "https" && !endpoint.https) {
            DsmError.MovedToHttps(if (target.port > 0) target.port else DsmEndpoint.DEFAULT_HTTPS_PORT)
        } else {
            DsmError.NotDsm("redirect to $location")
        }
    }

    private fun tlsError(e: SSLException): DsmError {
        val certificate = trust.lastCertificate() ?: return DsmError.Unreachable(e)
        if (certificate.sha256 == pinnedSha256) return DsmError.Unreachable(e)
        return DsmError.UntrustedCertificate(certificate, changed = pinnedSha256 != null)
    }

    private companion object {
        const val MAX_AUTH_VERSION = 7
        const val UNKNOWN_ERROR = 100
        const val CONNECT_TIMEOUT_MS = 8_000
        const val READ_TIMEOUT_MS = 30_000

        /** A transfer waits longer: DSM answers once the whole file is written. */
        const val TRANSFER_READ_TIMEOUT_MS = 300_000
        const val CHUNK_BYTES = 64 * 1_024
        const val ENTRY_API = "SYNO.Entry.Request"
        const val UPLOAD_API = "SYNO.FileStation.Upload"
        const val DOWNLOAD_API = "SYNO.FileStation.Download"
        const val DOWNLOAD_VERSION = 2
        const val FORM = "application/x-www-form-urlencoded; charset=utf-8"
    }
}

internal fun parseApiInfo(data: JSONObject): Map<String, DsmApi> = buildMap {
    for (name in data.keys()) {
        val api = data.optJSONObject(name) ?: continue
        put(
            name,
            DsmApi(
                name = name,
                path = api.optString("path", "entry.cgi"),
                minVersion = api.optInt("minVersion", 1),
                maxVersion = api.optInt("maxVersion", 1),
                jsonRequests = api.optString("requestFormat").equals("JSON", ignoreCase = true),
            ),
        )
    }
}

/** Form value of one parameter; JSON-format APIs want strings quoted and lists as JSON arrays. */
/** The key that holds the `data` of an answer whose data is a list rather than an object. */
internal const val LIST_DATA = "list_data"

/** The key that holds the `data` of an answer whose data is one plain value (a yes or no, a number, a text). */
internal const val VALUE_DATA = "value_data"

/**
 * The `data` of a successful answer; a list (Task Scheduler's run history) comes under [LIST_DATA], one plain value
 * (DSM Update's check_having_upgradeable_drives answers true or false) under [VALUE_DATA].
 */
internal fun dataObject(answer: JSONObject): JSONObject = when (val data = answer.opt("data")) {
    is JSONObject -> data
    is JSONArray -> JSONObject().put(LIST_DATA, data)
    is Boolean, is Number, is String -> JSONObject().put(VALUE_DATA, data)
    else -> JSONObject()
}

internal fun encodeValue(value: Any, json: Boolean): String = when {
    value is RawParam -> value.text
    !json -> if (value is Collection<*>) value.joinToString(",") else value.toString()
    value is String -> JSONObject.quote(value)
    value is Collection<*> -> JSONArray(value).toString()
    value is Map<*, *> -> JSONObject(value).toString()
    else -> value.toString()
}

private fun String.urlEncoded(): String = URLEncoder.encode(this, "UTF-8")

private fun formOf(params: Map<String, String>): ByteArray =
    params.entries.joinToString("&") { (k, v) -> "${k.urlEncoded()}=${v.urlEncoded()}" }.toByteArray()

/** A file name inside a quoted multipart header, escaped the way browsers do. */
private fun String.forHeader(): String = replace("\"", "%22").replace("\r", "%0D").replace("\n", "%0A")
