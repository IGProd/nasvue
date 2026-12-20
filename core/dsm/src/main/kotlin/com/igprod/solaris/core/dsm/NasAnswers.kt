package com.igprod.solaris.core.dsm

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * The last answers of the NAS's reads, kept on the phone in one folder per saved NAS, so a screen
 * shows at once what it showed last time, even after the app was closed, while it reads the NAS
 * again: [NasRepository.read] keeps the answers of a read, [NasRepository.kept] runs the same read on
 * them alone, without the network.
 *
 * An answer is found by its request (API, method, version and parameters). A read whose parameters
 * change each time (a time range) finds nothing and simply waits for the NAS. The folder is left out
 * of the phone's backups.
 */
internal class NasAnswers(private val root: File) {

    private val written = AtomicInteger()

    fun read(nasId: String, key: String): JSONObject? = try {
        file(nasId, key).takeIf { it.isFile }?.let { JSONObject(it.readText()) }
    } catch (_: Exception) {
        null
    }

    fun write(nasId: String, key: String, data: JSONObject) {
        val file = file(nasId, key)
        try {
            val folder = file.parentFile ?: return
            folder.mkdirs()
            // A whole file or none: a reader never sees half an answer.
            val temp = File.createTempFile("answer", ".tmp", folder)
            temp.writeText(data.toString())
            if (!temp.renameTo(file)) temp.delete()
        } catch (_: IOException) {
            return
        }
        if (written.incrementAndGet() % TRIM_EVERY == 0) trim(nasId)
    }

    /** Forgets every answer of [nasId] (the NAS was removed from the phone). */
    fun forget(nasId: String) {
        folder(nasId).deleteRecursively()
    }

    /** Keeps the newest [MAX_ANSWERS] of [nasId]; older ones are folders opened once long ago. */
    private fun trim(nasId: String) {
        val files = folder(nasId).listFiles()?.filter { it.isFile && it.name.endsWith(".json") } ?: return
        if (files.size <= MAX_ANSWERS) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_ANSWERS).forEach { it.delete() }
    }

    private fun folder(nasId: String) = File(root, nasId.filter { it.isLetterOrDigit() || it == '-' || it == '_' })

    private fun file(nasId: String, key: String) = File(folder(nasId), sha256(key) + ".json")

    private companion object {
        const val MAX_ANSWERS = 400
        const val TRIM_EVERY = 50

        fun sha256(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

/** In a coroutine with this element, [DsmClient] keeps the answers it gets from [nasId]. */
internal class KeepAnswers(
    private val answers: NasAnswers,
    private val nasId: String,
    private val scope: CoroutineScope,
) : AbstractCoroutineContextElement(Key) {

    /** Written in the background: the read that got the answer does not wait for the disk. */
    fun keep(key: String, data: JSONObject) {
        scope.launch { answers.write(nasId, key, data) }
    }

    companion object Key : CoroutineContext.Key<KeepAnswers>
}

/** In a coroutine with this element, [DsmClient] answers from what [nasId] answered before, never over the network. */
internal class ReplayAnswers(private val answers: NasAnswers, private val nasId: String) : AbstractCoroutineContextElement(Key) {

    fun answer(key: String): JSONObject = answers.read(nasId, key) ?: throw DsmError.NotKept()

    companion object Key : CoroutineContext.Key<ReplayAnswers>
}

/** The request an answer belongs to; the session is not part of it. */
internal fun answerKey(api: String, method: String, version: Int, params: Map<String, Any?>): String =
    "$api|$method|$version|" + params.entries.sortedBy { it.key }
        .mapNotNull { (name, value) -> value?.let { name + "=" + encodeValue(it, json = true) } }
        .joinToString("&")

internal const val API_INFO_KEY = "SYNO.API.Info"
