package com.igprod.solaris.feature.protection

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.igprod.solaris.core.designsystem.component.SolarisBackground
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.theme.DarkPalette
import com.igprod.solaris.core.designsystem.theme.LightPalette
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisTheme
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.AccountProtection
import com.igprod.solaris.core.model.AutoBlock
import com.igprod.solaris.core.model.LockRule
import com.igprod.solaris.core.model.NasQuota
import com.igprod.solaris.core.model.NasUser
import com.igprod.solaris.core.model.PasswordRules
import com.igprod.solaris.core.model.SessionRules
import com.igprod.solaris.core.model.SignInSettings
import com.igprod.solaris.core.model.TwoFactorMember
import com.igprod.solaris.core.model.TwoFactorScope
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pictures of the Security page's dialogs (Auto Block, Account Protection, a Let's Encrypt certificate), to look
 * at their layout without a NAS. They run only with
 * `./gradlew :feature:protection:testDebugUnitTest --tests '*SecurityPictures*' -Pscreenshots` and land in
 * `feature/protection/build/outputs/roborazzi/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class SecurityPictures {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** A dialog has its own window, so the picture is of the whole screen. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun shootDialog(name: String, dark: Boolean, dialog: @Composable () -> Unit) {
        // MainActivity sets the palette before it composes; the pictures do the same.
        SolarisColors.palette = if (dark) DarkPalette else LightPalette
        compose.mainClock.autoAdvance = false
        compose.setContent {
            SolarisTheme {
                SolarisBackground {}
                dialog()
            }
        }
        compose.mainClock.advanceTimeBy(3_000)
        captureScreenRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** The palette is shared by every test in the process: leave it light. */
    @After
    fun lightAgain() {
        SolarisColors.palette = LightPalette
    }

    private val rule = AutoBlock(enabled = true, attempts = 10, withinMinutes = 5, expires = true, expireDays = 1)

    private val accounts = AccountProtection(enabled = true, untrusted = LockRule(5, 1, 30), trusted = LockRule(10, 1, 30))

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun autoBlockRule() = shootDialog("dialog-autoblock-rule", dark = false) { AutoBlockRuleDialog(rule, busy = false, {}, {}) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun autoBlockRuleDark() = shootDialog("dialog-autoblock-rule-dark", dark = true) { AutoBlockRuleDialog(rule, busy = false, {}, {}) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun blockAddress() = shootDialog("dialog-block-address", dark = false) { AddAddressDialog(allow = false, busy = false, { _, _ -> }, {}) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun accountProtection() = shootDialog("dialog-account-protection", dark = false) { AccountProtectionDialog(accounts, busy = false, {}, {}) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun accountProtectionDark() = shootDialog("dialog-account-protection-dark", dark = true) {
        AccountProtectionDialog(accounts, busy = false, {}, {})
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun letsEncrypt() {
        // Made outside the composition, as the app's ViewModel factory does (lint: ViewModelConstructorInComposable).
        val viewModel = SecurityViewModel(NasRepository.get(compose.activity))
        shootDialog("dialog-letsencrypt", dark = false) {
            CertificateDialog(CertificateAsk.New, SecurityUiState(letsEncryptEmails = listOf("admin@example.com")), viewModel, {})
        }
    }

    private val quotas = listOf(
        NasQuota("homes", "/volume1", limitMb = 102_400, usedMb = 18_432),
        NasQuota("media", "/volume1", usedMb = 245_760),
        NasQuota("photo", "/volume1", usedMb = 61_440, groupLimitMb = 204_800),
        NasQuota(null, "/volume2", limitMb = 51_200, usedMb = 0),
    )

    /** An account's page down to its quotas: no groups and no folders, so the quota rows show on one screen. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun userQuotas() {
        val viewModel = UsersViewModel(NasRepository.get(compose.activity))
        val state = UsersUiState(
            loading = false,
            users = listOf(NasUser("anna", description = "Family")),
            detail = PeopleDetail("anna", group = false, links = emptySet(), grants = emptyList(), quotas = quotas),
        )
        shootDialog("page-user-quotas", dark = false) { UsersScreen(state, PaddingValues(), {}, viewModel) }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun userQuota() = shootDialog("dialog-user-quota", dark = false) { QuotaDialog("anna", quotas[2], {}, {}) }

    private val rules = PasswordRules(
        enabled = true, excludeName = true, mixedCase = true, digits = true, minLengthOn = true, minLength = 10, excludeCommon = true,
        changeAtFirstSignIn = true,
    )

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun passwordRules() = shootDialog("page-password-rules", dark = false) {
        SolarisPage("Password rules", onBack = {}) { PasswordRulesPage(UsersUiState(loading = false, rules = rules), {}, {}, {}) }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun passwordRulesDark() = shootDialog("page-password-rules-dark", dark = true) {
        SolarisPage("Password rules", onBack = {}) { PasswordRulesPage(UsersUiState(loading = false, rules = rules), {}, {}, {}) }
    }

    /** As the owner's NAS answered on 7 Dec 2026: chosen accounts, adaptive MFA on, this app's account without 2-factor. */
    private val signIn = SecurityUiState(
        loading = false,
        signIn = SignInSettings(TwoFactorScope.Chosen, adaptiveMfa = true, session = SessionRules(), mailOn = true, ownTwoFactor = false),
        twoFactorMembers = listOf(
            TwoFactorMember("1024", "admin", "System default user", group = false, enforced = true),
            TwoFactorMember("1027", "nadia", group = false, enforced = true),
            TwoFactorMember("1028", "yousef", group = false, enforced = false),
            TwoFactorMember("101", "administrators", "System default admin group", group = true, enforced = false),
        ),
    )

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun signIn() = shootDialog("page-sign-in", dark = false) {
        SolarisPage("Sign-in", onBack = {}) { SignInPage(signIn, {}, { _, _ -> }, {}, {}, {}, {}) }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    fun signInDark() = shootDialog("page-sign-in-dark", dark = true) {
        SolarisPage("Sign-in", onBack = {}) { SignInPage(signIn, {}, { _, _ -> }, {}, {}, {}, {}) }
    }

    /** Below the 2-factor part: the session rules, DSM's defaults with a 4-hour idle sign-out. */
    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun signInSessions() = shootDialog("page-sign-in-sessions", dark = false) {
        val sessions = SecurityUiState(loading = false, signIn = SignInSettings(session = SessionRules(logoutMinutes = 240)))
        SolarisPage("Sign-in", onBack = {}) { SignInPage(sessions, {}, { _, _ -> }, {}, {}, {}, {}) }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun logout() = shootDialog("dialog-sign-in-logout", dark = false) { LogoutDialog(SessionRules(), {}, {}) }
}
