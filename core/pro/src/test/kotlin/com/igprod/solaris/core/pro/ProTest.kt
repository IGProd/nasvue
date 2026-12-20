package com.igprod.solaris.core.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature

class ProTest {

    @Test
    fun onlyAPaidSignedProPurchaseOnAGenuineApkUnlocksPro() {
        val good = Owned(pro = true, paid = true, signed = true)
        assertEquals(Plan.Pro, planOf(listOf(good), genuine = true))
        assertEquals(Plan.Free, planOf(listOf(good), genuine = false))
        assertEquals(Plan.Free, planOf(listOf(good.copy(paid = false)), genuine = true))
        assertEquals(Plan.Free, planOf(listOf(good.copy(signed = false)), genuine = true))
        assertEquals(Plan.Free, planOf(listOf(good.copy(pro = false)), genuine = true))
        assertEquals(Plan.Free, planOf(emptyList(), genuine = true))
        assertEquals(Plan.Pro, planOf(listOf(good.copy(pro = false), good), genuine = true))
    }

    @Test
    fun theTrialCountsSevenDaysFromTheInstall() {
        val installed = 1_764_000_000_000L
        val day = 86_400_000L
        assertEquals(TRIAL_DAYS, trialDaysLeft(installed, installed))
        assertEquals(7, trialDaysLeft(installed, installed + day - 1))
        assertEquals(6, trialDaysLeft(installed, installed + day))
        assertEquals(1, trialDaysLeft(installed, installed + 7 * day - 1))
        assertEquals(0, trialDaysLeft(installed, installed + 7 * day))
        assertEquals(0, trialDaysLeft(installed, installed + 40 * day))
        // A clock set back before the install, or no install time, ends it.
        assertEquals(0, trialDaysLeft(installed, installed - 1))
        assertEquals(0, trialDaysLeft(0L, installed))
    }

    @Test
    fun aPurchaseOutlastsTheTrial() {
        assertEquals(Plan.Pro, planWith(Plan.Pro, trialDays = 3))
        assertEquals(Plan.Pro, planWith(Plan.Pro, trialDays = 0))
        assertEquals(Plan.Trial, planWith(Plan.Free, trialDays = 1))
        assertEquals(Plan.Free, planWith(Plan.Free, trialDays = 0))
    }

    @Test
    fun playSignatureIsChecked() {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val json = """{"productId":"$PRO_PRODUCT_ID","purchaseState":0}"""
        val signature = Signature.getInstance("SHA1withRSA").run {
            initSign(pair.private)
            update(json.toByteArray())
            sign()
        }
        val key = pair.public.encoded
        assertTrue(Tamper.signedBy(key, json, signature))
        assertFalse(Tamper.signedBy(key, json.replace("0}", "1}"), signature))
        val other = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().public.encoded
        assertFalse(Tamper.signedBy(other, json, signature))
        assertFalse(Tamper.signedBy(byteArrayOf(1, 2, 3), json, signature))
    }
}
