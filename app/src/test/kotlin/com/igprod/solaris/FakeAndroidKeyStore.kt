package com.igprod.solaris

import android.security.keystore.KeyGenParameterSpec
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.spec.AlgorithmParameterSpec
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * The Android Keystore for tests on the JVM, which has none: signing in seals the NAS password with a Keystore key
 * (NasAccountStore), so without it the walk's demo sign-in fails. Robolectric has no Keystore either; a provider of the
 * same name is the usual stand-in. Its AES keys are made in software and kept in memory, by alias.
 */
internal object FakeAndroidKeyStore {

    private const val NAME = "AndroidKeyStore"
    private val keys = ConcurrentHashMap<String, Key>()

    fun install() {
        if (Security.getProvider(NAME) == null) Security.addProvider(Store())
    }

    private class Store : Provider(NAME, 1.0, "In-memory Android Keystore for JVM tests") {
        init {
            put("KeyStore.$NAME", Keys::class.java.name)
            put("KeyGenerator.AES", AesKeys::class.java.name)
        }
    }

    /** The keys made so far; only what NasAccountStore uses: load, then a key by its alias. */
    class Keys : KeyStoreSpi() {
        override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit
        override fun engineGetKey(alias: String, password: CharArray?): Key? = keys[alias]
        override fun engineContainsAlias(alias: String) = keys.containsKey(alias)
        override fun engineIsKeyEntry(alias: String) = keys.containsKey(alias)
        override fun engineAliases(): Enumeration<String> = Collections.enumeration(keys.keys)
        override fun engineSize() = keys.size
        override fun engineDeleteEntry(alias: String) {
            keys.remove(alias)
        }

        override fun engineSetKeyEntry(alias: String, key: Key, password: CharArray?, chain: Array<out Certificate>?) {
            keys[alias] = key
        }

        override fun engineSetKeyEntry(alias: String, key: ByteArray, chain: Array<out Certificate>?) = unsupported()
        override fun engineSetCertificateEntry(alias: String, cert: Certificate) = unsupported()
        override fun engineGetCertificateChain(alias: String): Array<Certificate>? = null
        override fun engineGetCertificate(alias: String): Certificate? = null
        override fun engineGetCertificateAlias(cert: Certificate): String? = null
        override fun engineIsCertificateEntry(alias: String) = false
        override fun engineGetCreationDate(alias: String): Date? = null
        override fun engineStore(stream: OutputStream?, password: CharArray?) = unsupported()
    }

    /** An AES key of the spec's size, kept under the spec's alias, as the Keystore does. */
    class AesKeys : KeyGeneratorSpi() {
        private var spec: KeyGenParameterSpec? = null

        override fun engineInit(params: AlgorithmParameterSpec?, random: SecureRandom?) {
            spec = params as KeyGenParameterSpec
        }

        override fun engineInit(random: SecureRandom?) = unsupported()
        override fun engineInit(keysize: Int, random: SecureRandom?) = unsupported()

        override fun engineGenerateKey(): SecretKey {
            val spec = checkNotNull(spec) { "init the generator with a KeyGenParameterSpec first" }
            val bytes = ByteArray(spec.keySize / Byte.SIZE_BITS).also(SecureRandom()::nextBytes)
            return SecretKeySpec(bytes, "AES").also { keys[spec.keystoreAlias] = it }
        }
    }

    private fun unsupported(): Nothing = throw UnsupportedOperationException("not used by the app")
}
