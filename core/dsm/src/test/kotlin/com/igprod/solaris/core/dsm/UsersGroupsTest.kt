package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.ShareRight
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class UsersGroupsTest {

    @Test
    fun usersKnowWhetherTheyMaySignIn() {
        val users = usersOf(
            JSONArray(
                """[{"name":"admin","description":"System default user","email":"","expired":"now"},
                {"name":"anna","description":"","email":"anna@example.com","expired":"normal"},
                {"name":"temp","expired":"2026/12/31"},{"description":"no name"}]""",
            ),
        )
        assertEquals(listOf("admin", "anna", "temp"), users.map { it.name })
        assertTrue(users[0].disabled)
        assertFalse(users[1].disabled)
        assertNull(users[1].expires)
        assertEquals("2026/12/31", users[2].expires)
    }

    @Test
    fun systemGroupsAreMarked() {
        val groups = groupsOf(JSONArray("""[{"name":"administrators","gid":101},{"name":"family","description":"Home","gid":65536}]"""))
        assertTrue(groups[0].system)
        assertFalse(groups[1].system)
        assertEquals("Home", groups[1].description)
    }

    @Test
    fun grantsReadTheStrongestRight() {
        val grants = grantsOf(
            JSONArray(
                """[{"name":"photo","is_readonly":false,"is_writable":true,"is_deny":false,"is_custom":false},
                {"name":"docs","is_readonly":true,"is_writable":false,"is_deny":false,"is_custom":true},
                {"name":"secret","is_readonly":false,"is_writable":true,"is_deny":true},
                {"name":"music"}]""",
            ),
        )
        assertEquals(listOf(ShareRight.ReadWrite, ShareRight.ReadOnly, ShareRight.Deny, ShareRight.None), grants.map { it.right })
        assertTrue(grants[1].custom)
    }

    @Test
    fun base64MatchesTheJdk() {
        for (size in 0..40) {
            val bytes = ByteArray(size) { (it * 37 + 11).toByte() }
            assertEquals(Base64.getEncoder().encodeToString(bytes), base64(bytes))
        }
    }

    @Test
    fun keyDerivationMatchesOpenssl() {
        // openssl enc -aes-256-cbc -md md5 -S 0001020304050607 -pass pass:secret -P
        val keyAndIv = keyAndIv("secret".toByteArray(), byteArrayOf(0, 1, 2, 3, 4, 5, 6, 7))
        assertEquals("035FB8145B73CF111570DC936112BE9C375A5D3D8B915BC213BDBEF9DBFB7851" + "1D112C3C48B1D30DBCEEAFF080816BE4", keyAndIv.hex())
    }

    @Test
    fun sealOpensWithTheNasKey() {
        val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val modulus = (keys.public as RSAPublicKey).modulus
        val sealed = JSONObject(seal(linkedMapOf("password" to "\"p@ss word\"", "__cIpHeRtOkEn" to "1700000000"), modulus))

        val passphrase = Cipher.getInstance("RSA/ECB/PKCS1Padding")
            .apply { init(Cipher.DECRYPT_MODE, keys.private) }
            .doFinal(Base64.getDecoder().decode(sealed.getString("rsa")))
        // A 2048-bit key holds 245 bytes in one PKCS #1 block.
        assertEquals(245, passphrase.size)

        val aes = Base64.getDecoder().decode(sealed.getString("aes"))
        assertEquals("Salted__", String(aes, 0, 8))
        val keyAndIv = keyAndIv(passphrase, aes.copyOfRange(8, 16))
        val plain = Cipher.getInstance("AES/CBC/PKCS5Padding")
            .apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(keyAndIv, 0, 32, "AES"), IvParameterSpec(keyAndIv, 32, 16)) }
            .doFinal(aes, 16, aes.size - 16)
        assertEquals("password=%22p%40ss+word%22&__cIpHeRtOkEn=1700000000", String(plain))
    }

    @Test
    fun rawParametersAreNotEncodedAgain() {
        assertEquals("{\"rsa\":\"x\"}", encodeValue(RawParam("{\"rsa\":\"x\"}"), json = true))
        assertEquals("\"bob\"", encodeValue("bob", json = true))
    }

    private fun ByteArray.hex(): String = joinToString("") { "%02X".format(it) }
}
