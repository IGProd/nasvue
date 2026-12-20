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
import com.igprod.solaris.core.designsystem.component.DialogNote
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.ValueRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.model.PasswordRules
import com.igprod.solaris.core.designsystem.R as DesignR

/** A number of the password rules, changed in a short dialog. */
internal enum class RuleNumber(val range: IntRange) {
    /** DSM takes passwords up to 127 characters. */
    MinLength(1..127),
    History(1..99),
}

/**
 * Users > menu > Password rules: DSM's User & Group > Advanced > Password settings, on a page of its own (the owner
 * wants dialogs short). Each switch saves at once, as Settings' switches do. Free: rules protect every account.
 */
@Composable
internal fun PasswordRulesPage(state: UsersUiState, onSave: (PasswordRules) -> Unit, onNumber: (RuleNumber) -> Unit, onRetry: () -> Unit) {
    val rules = state.rules
    when {
        rules == null && state.rulesFailure != null ->
            MessageCard(failureText(state.rulesFailure), action = stringResource(DesignR.string.action_retry), onAction = onRetry)
        rules == null -> LoadingRows(stringResource(R.string.users_reading))
        else -> {
            val busy = state.rulesSaving
            GlassCard {
                ToggleRow(stringResource(R.string.rules_strength), rules.enabled, { onSave(rules.copy(enabled = it)) }, body = stringResource(R.string.rules_strength_body), busy = busy)
            }
            if (rules.enabled) {
                SectionLabel(stringResource(R.string.rules_section))
                GlassCard {
                    Column {
                        ToggleRow(stringResource(R.string.rules_name), rules.excludeName, { onSave(rules.copy(excludeName = it)) }, busy = busy)
                        RowDivider()
                        ToggleRow(stringResource(R.string.rules_case), rules.mixedCase, { onSave(rules.copy(mixedCase = it)) }, busy = busy)
                        RowDivider()
                        ToggleRow(stringResource(R.string.rules_digits), rules.digits, { onSave(rules.copy(digits = it)) }, busy = busy)
                        RowDivider()
                        ToggleRow(stringResource(R.string.rules_special), rules.specialCharacters, { onSave(rules.copy(specialCharacters = it)) }, busy = busy)
                        RowDivider()
                        ToggleRow(stringResource(R.string.rules_common), rules.excludeCommon, { onSave(rules.copy(excludeCommon = it)) }, busy = busy)
                        RowDivider()
                        ToggleRow(stringResource(R.string.rules_length), rules.minLengthOn, { onSave(rules.copy(minLengthOn = it)) }, busy = busy)
                        if (rules.minLengthOn) {
                            RowDivider()
                            ValueRow(stringResource(R.string.rules_length_value), rules.minLength.toString(), onClick = { onNumber(RuleNumber.MinLength) }, busy = busy)
                        }
                        RowDivider()
                        ToggleRow(stringResource(R.string.rules_history), rules.excludeHistory, { onSave(rules.copy(excludeHistory = it)) }, busy = busy)
                        if (rules.excludeHistory) {
                            RowDivider()
                            ValueRow(stringResource(R.string.rules_history_value), rules.historyCount.toString(), onClick = { onNumber(RuleNumber.History) }, busy = busy)
                        }
                    }
                }
            }
            SectionLabel(stringResource(R.string.rules_section_new))
            GlassCard {
                ToggleRow(stringResource(R.string.rules_first_sign_in), rules.changeAtFirstSignIn, { onSave(rules.copy(changeAtFirstSignIn = it)) }, busy = busy)
            }
        }
    }
}

/** The minimum length, or how many past passwords DSM remembers, typed in a short dialog. */
@Composable
internal fun RuleNumberDialog(rules: PasswordRules, number: RuleNumber, onSave: (PasswordRules) -> Unit, onDismiss: () -> Unit) {
    val current = if (number == RuleNumber.MinLength) rules.minLength else rules.historyCount
    var text by rememberSaveable { mutableStateOf(current.toString()) }
    val value = text.toIntOrNull()?.takeIf { it in number.range }
    ConfirmDialog(
        title = stringResource(if (number == RuleNumber.MinLength) R.string.rules_length_value else R.string.rules_history_value),
        body = stringResource(R.string.rules_number_body, number.range.first, number.range.last),
        confirm = stringResource(R.string.users_save),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = {
            if (value != null) onSave(if (number == RuleNumber.MinLength) rules.copy(minLength = value) else rules.copy(historyCount = value))
        },
        onDismiss = onDismiss,
    ) {
        SolarisField(
            text,
            { typed -> text = typed.filter(Char::isDigit).take(3) },
            label = stringResource(if (number == RuleNumber.MinLength) R.string.rules_length_value else R.string.rules_history_value),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        if (text.isNotEmpty() && value == null) DialogNote(stringResource(R.string.rules_number_body, number.range.first, number.range.last), error = true)
    }
}
