package com.igprod.solaris.core.model

/** Who DSM makes sign in with a second step (Control Panel > Security > Account > 2-factor authentication). */
enum class TwoFactorScope { Nobody, Admins, Everyone, Chosen }

/** An account or a group in DSM's list for [TwoFactorScope.Chosen]: [enforced] ones must sign in with a second step. */
data class TwoFactorMember(val id: String, val name: String, val description: String = "", val group: Boolean, val enforced: Boolean)

/** Control Panel > Security > Security: how DSM keeps people signed in. */
data class SessionRules(
    /** Minutes without use before DSM signs a web session out. */
    val logoutMinutes: Int = 15,
    val staySignedIn: Boolean = true,
    /** Trusted devices skip the second step. */
    val trustDevices: Boolean = true,
    /** Someone who lost their 2-factor device can get back in by email. */
    val lostDevice: Boolean = true,
    /** DSM drops the check that a session keeps the address it signed in from. */
    val skipIpCheck: Boolean = false,
    val csrf: Boolean = true,
    val csp: Boolean = true,
    /** Every session ends when DSM restarts. */
    val clearOnRestart: Boolean = true,
)

/**
 * DSM's sign-in settings, each null when DSM does not answer it: [adaptiveMfa] needs the Secure SignIn package,
 * [mailOn] (email notifications) is what DSM's page asks for before 2-factor for others, and [ownTwoFactor] is
 * whether the app's own account has set its second step up.
 */
data class SignInSettings(
    val twoFactor: TwoFactorScope? = null,
    val adaptiveMfa: Boolean? = null,
    val session: SessionRules? = null,
    val mailOn: Boolean? = null,
    val ownTwoFactor: Boolean? = null,
)
