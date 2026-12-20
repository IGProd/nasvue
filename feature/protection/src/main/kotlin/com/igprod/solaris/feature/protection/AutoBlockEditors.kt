package com.igprod.solaris.feature.protection

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.DialogCard
import com.igprod.solaris.core.designsystem.component.DialogNote
import com.igprod.solaris.core.designsystem.component.NumberRow
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.model.AccountProtection
import com.igprod.solaris.core.model.AutoBlock
import com.igprod.solaris.core.model.LockRule
import com.igprod.solaris.core.designsystem.R as DesignR

/** The largest number each field takes: DSM checks the rest. */
private const val MAX_DIGITS = 5

/**
 * Auto Block's rule (Pro): on or off, how many failed sign-ins within how many minutes block an
 * address, and whether a block ends by itself after some days. DSM's Security page, Protection tab.
 */
@Composable
internal fun AutoBlockRuleDialog(rule: AutoBlock, busy: Boolean, onSave: (AutoBlock) -> Unit, onDismiss: () -> Unit) {
    var enabled by rememberSaveable { mutableStateOf(rule.enabled) }
    var attempts by rememberSaveable { mutableStateOf(rule.attempts.positiveText(DEFAULT_ATTEMPTS)) }
    var minutes by rememberSaveable { mutableStateOf(rule.withinMinutes.positiveText(DEFAULT_MINUTES)) }
    var expires by rememberSaveable { mutableStateOf(rule.expires) }
    var days by rememberSaveable { mutableStateOf(rule.expireDays.positiveText(DEFAULT_DAYS)) }
    val attemptsValue = attempts.positive()
    val minutesValue = minutes.positive()
    val daysValue = days.positive()
    val valid = !enabled || (attemptsValue != null && minutesValue != null && (!expires || daysValue != null))
    ConfirmDialog(
        title = stringResource(R.string.security_rule_title),
        body = stringResource(R.string.security_rule_body),
        confirm = stringResource(R.string.security_rule_save),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = {
            if (valid) {
                onSave(
                    AutoBlock(
                        enabled = enabled,
                        attempts = attemptsValue ?: rule.attempts,
                        withinMinutes = minutesValue ?: rule.withinMinutes,
                        expires = expires,
                        expireDays = daysValue ?: rule.expireDays,
                    ),
                )
            }
        },
        onDismiss = onDismiss,
        busy = busy,
    ) {
        DialogCard {
            Column {
                ToggleRow(stringResource(R.string.security_rule_on), checked = enabled, onCheckedChange = { enabled = it })
                if (enabled) {
                    RowDivider()
                    NumberRow(stringResource(R.string.security_rule_attempts), attempts, { attempts = it }, digits = MAX_DIGITS)
                    RowDivider()
                    NumberRow(stringResource(R.string.security_rule_minutes), minutes, { minutes = it }, digits = MAX_DIGITS)
                    RowDivider()
                    ToggleRow(
                        stringResource(R.string.security_rule_expires),
                        checked = expires,
                        onCheckedChange = { expires = it },
                        body = stringResource(R.string.security_rule_expires_body),
                    )
                    if (expires) {
                        RowDivider()
                        NumberRow(stringResource(R.string.security_rule_days), days, { days = it }, digits = MAX_DIGITS)
                    }
                }
            }
        }
        if (!valid) DialogNote(stringResource(R.string.security_rule_invalid), error = true)
    }
}

/**
 * Adds an address (Pro) to the allow list ([allow]: Auto Block never blocks it) or to the block list,
 * for some days or until it is removed. Blocking the phone's own address would cut it off: the dialog says so.
 */
@Composable
internal fun AddAddressDialog(allow: Boolean, busy: Boolean, onAdd: (ip: String, days: Int) -> Unit, onDismiss: () -> Unit) {
    var ip by rememberSaveable { mutableStateOf("") }
    var ends by rememberSaveable { mutableStateOf(false) }
    var days by rememberSaveable { mutableStateOf(DEFAULT_DAYS.toString()) }
    val address = ip.trim()
    val valid = looksLikeAddress(address) && (allow || !ends || days.positive() != null)
    ConfirmDialog(
        title = stringResource(if (allow) R.string.security_add_allow_title else R.string.security_add_block_title),
        body = stringResource(if (allow) R.string.security_add_allow_body else R.string.security_add_block_body),
        confirm = stringResource(R.string.security_add),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = { if (valid) onAdd(address, if (allow || !ends) 0 else days.positive() ?: 0) },
        onDismiss = onDismiss,
        danger = !allow,
        busy = busy,
    ) {
        SolarisField(
            ip,
            { ip = it },
            label = stringResource(R.string.security_address),
            placeholder = stringResource(R.string.security_address_hint),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        if (!allow) {
            DialogCard {
                Column {
                    ToggleRow(stringResource(R.string.security_add_block_ends), checked = ends, onCheckedChange = { ends = it })
                    if (ends) {
                        RowDivider()
                        NumberRow(stringResource(R.string.security_rule_days), days, { days = it }, digits = MAX_DIGITS)
                    }
                }
            }
        }
        if (address.isNotEmpty() && !looksLikeAddress(address)) {
            DialogNote(stringResource(R.string.security_address_invalid), error = true)
        }
    }
}

/**
 * Account Protection (Pro): on or off, and for untrusted and for trusted clients how many failed sign-ins within
 * how many minutes lock a client out, and for how many minutes. DSM's Security page, Account tab.
 */
@Composable
internal fun AccountProtectionDialog(protection: AccountProtection, busy: Boolean, onSave: (AccountProtection) -> Unit, onDismiss: () -> Unit) {
    var enabled by rememberSaveable { mutableStateOf(protection.enabled) }
    var untrustedTries by rememberSaveable { mutableStateOf(protection.untrusted.tries.positiveText(DEFAULT_ATTEMPTS)) }
    var untrustedMinutes by rememberSaveable { mutableStateOf(protection.untrusted.minutes.positiveText(DEFAULT_LOCK_WINDOW)) }
    var untrustedLock by rememberSaveable { mutableStateOf(protection.untrusted.lockMinutes.positiveText(DEFAULT_LOCK_MINUTES)) }
    var trustedTries by rememberSaveable { mutableStateOf(protection.trusted.tries.positiveText(DEFAULT_ATTEMPTS)) }
    var trustedMinutes by rememberSaveable { mutableStateOf(protection.trusted.minutes.positiveText(DEFAULT_LOCK_WINDOW)) }
    var trustedLock by rememberSaveable { mutableStateOf(protection.trusted.lockMinutes.positiveText(DEFAULT_LOCK_MINUTES)) }
    // One rule in view at a time, so the dialog stays short: the chips switch between them.
    var trustedShown by rememberSaveable { mutableStateOf(false) }
    val untrustedRule = ruleOf(untrustedTries, untrustedMinutes, untrustedLock)
    val trustedRule = ruleOf(trustedTries, trustedMinutes, trustedLock)
    val valid = !enabled || (untrustedRule != null && trustedRule != null)
    ConfirmDialog(
        title = stringResource(R.string.security_accounts),
        body = stringResource(R.string.security_accounts_dialog_body),
        confirm = stringResource(R.string.security_rule_save),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = {
            if (valid) {
                onSave(AccountProtection(enabled, untrustedRule ?: protection.untrusted, trustedRule ?: protection.trusted))
            }
        },
        onDismiss = onDismiss,
        busy = busy,
    ) {
        DialogCard {
            ToggleRow(stringResource(R.string.security_accounts_on), checked = enabled, onCheckedChange = { enabled = it })
        }
        if (enabled) {
            SolarisChipTabs(
                listOf(stringResource(R.string.security_accounts_untrusted_title), stringResource(R.string.security_accounts_trusted_title)),
                selected = if (trustedShown) 1 else 0,
                onSelect = { trustedShown = it == 1 },
                equalWidths = true,
            )
            if (trustedShown) {
                RuleCard(trustedTries, { trustedTries = it }, trustedMinutes, { trustedMinutes = it }, trustedLock, { trustedLock = it })
            } else {
                RuleCard(untrustedTries, { untrustedTries = it }, untrustedMinutes, { untrustedMinutes = it }, untrustedLock, { untrustedLock = it })
            }
        }
        if (!valid) DialogNote(stringResource(R.string.security_rule_invalid), error = true)
    }
}

/** One Account Protection rule: how many failed sign-ins, within how many minutes, lock a client out for how long. */
@Composable
private fun RuleCard(
    tries: String,
    onTries: (String) -> Unit,
    minutes: String,
    onMinutes: (String) -> Unit,
    lock: String,
    onLock: (String) -> Unit,
) {
    DialogCard {
        Column {
            NumberRow(stringResource(R.string.security_rule_attempts), tries, onTries, digits = RULE_DIGITS)
            RowDivider()
            NumberRow(stringResource(R.string.security_rule_minutes), minutes, onMinutes, digits = RULE_DIGITS)
            RowDivider()
            NumberRow(stringResource(R.string.security_accounts_lock_minutes), lock, onLock, digits = RULE_DIGITS)
        }
    }
}

/** The rule typed, or null while a field is not a whole number from 1. */
private fun ruleOf(tries: String, minutes: String, lock: String): LockRule? =
    LockRule(tries.positive() ?: return null, minutes.positive() ?: return null, lock.positive() ?: return null)

private const val DEFAULT_ATTEMPTS = 10
private const val DEFAULT_MINUTES = 5
private const val DEFAULT_DAYS = 1
private const val DEFAULT_LOCK_WINDOW = 1
private const val DEFAULT_LOCK_MINUTES = 30

/** DSM's Account Protection fields take up to 3 digits. */
private const val RULE_DIGITS = 3

private fun Int.positiveText(default: Int): String = (if (this > 0) this else default).toString()

private fun String.positive(): Int? = trim().toIntOrNull()?.takeIf { it > 0 }

/** An IPv4 or IPv6 address, as DSM's Auto Block takes one; DSM checks it again. */
internal fun looksLikeAddress(text: String): Boolean =
    IPV4.matches(text) && text.split('.').all { it.toInt() <= 255 } || (':' in text && IPV6.matches(text))

private val IPV4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")
private val IPV6 = Regex("""[0-9A-Fa-f:.]{2,45}""")
