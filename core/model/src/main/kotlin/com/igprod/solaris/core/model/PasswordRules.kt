package com.igprod.solaris.core.model

/** Control Panel > User & Group > Advanced > Password settings: DSM's rules for every new password. */
data class PasswordRules(
    /** The strength rules apply; the ones below only count while this is on. */
    val enabled: Boolean = false,
    /** Not the account's name or description. */
    val excludeName: Boolean = false,
    /** Upper and lower case letters. */
    val mixedCase: Boolean = false,
    val digits: Boolean = false,
    val specialCharacters: Boolean = false,
    val minLengthOn: Boolean = false,
    val minLength: Int = 6,
    /** Not one of the passwords DSM knows as common. */
    val excludeCommon: Boolean = false,
    /** Not one of the account's last [historyCount] passwords. */
    val excludeHistory: Boolean = false,
    val historyCount: Int = 1,
    /** A new account changes its password the first time it signs in. */
    val changeAtFirstSignIn: Boolean = false,
    /** Users reset a forgotten password by email; shown in DSM only, kept as it is. */
    val resetByEmail: Boolean = false,
)
