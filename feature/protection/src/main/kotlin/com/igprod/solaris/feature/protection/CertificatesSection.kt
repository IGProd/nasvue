package com.igprod.solaris.feature.protection

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.igprod.solaris.core.designsystem.component.ActionSheet
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.DialogCard
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.SheetAction
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.model.NasCertificate
import com.igprod.solaris.core.pro.ProGate
import java.text.DateFormat
import java.util.Date
import com.igprod.solaris.core.designsystem.R as DesignR

/** A certificate expiring within this many days says so in its card. */
private const val SOON_DAYS = 30
private const val DAY_SECONDS = 86_400L

/** What the certificates page asks about next. */
internal sealed interface CertificateAsk {
    data object New : CertificateAsk
    data class Renew(val certificate: NasCertificate) : CertificateAsk
    data class MakeDefault(val certificate: NasCertificate) : CertificateAsk
    data class Describe(val certificate: NasCertificate) : CertificateAsk
    data class Assign(val certificate: NasCertificate) : CertificateAsk
    data class Delete(val certificate: NasCertificate) : CertificateAsk
}

/**
 * The NAS's certificates, the default one first (Control Panel > Security > Certificate). Each opens its
 * actions; the page's + button asks Let's Encrypt for a new one. Every change is Pro.
 */
@Composable
internal fun Certificates(state: SecurityUiState, onOpen: (NasCertificate) -> Unit) {
    if (NEW_CERTIFICATE_KEY in state.working) MessageCard(stringResource(R.string.certificates_creating))
    val list = state.certificates
    val failure = state.certificatesFailure
    when {
        list == null && failure != null -> MessageCard(failureText(failure))
        list == null -> LoadingRows(stringResource(R.string.certificates_loading))
        list.isEmpty() -> MessageCard(stringResource(R.string.certificates_none))
        else -> {
            val now = System.currentTimeMillis() / 1000
            list.forEach { certificate ->
                val left = certificate.expires?.let { (it - now) / DAY_SECONDS }
                ItemCard(
                    art = DesignR.drawable.sol_badge_check,
                    title = certificate.commonName.ifEmpty { certificate.description },
                    lines = listOf(
                        stringResource(R.string.certificates_issuer, certificate.issuerOrganization.ifEmpty { certificate.issuer }),
                        when {
                            certificate.expires == null -> stringResource(R.string.certificates_expiry_unknown)
                            left != null && left < 0 -> stringResource(R.string.certificates_expired, dayText(certificate.expires!!))
                            else -> stringResource(R.string.certificates_expires, dayText(certificate.expires!!))
                        },
                        if (certificate.services.isEmpty()) {
                            stringResource(R.string.certificates_no_service)
                        } else {
                            stringResource(R.string.certificates_used_by, certificate.services.joinToString { it.name })
                        },
                    ),
                    status = when {
                        certificate.broken -> stringResource(R.string.certificates_broken) to false
                        left != null && left < 0 -> stringResource(R.string.certificates_status_expired) to false
                        left != null && left < SOON_DAYS -> pluralStringResource(R.plurals.certificates_days_left, left.toInt(), left.toInt()) to false
                        certificate.isDefault -> stringResource(R.string.certificates_default) to true
                        else -> null
                    },
                    busy = certificateKey(certificate.id) in state.working,
                    onClick = { onOpen(certificate) },
                    maxLines = 2,
                )
            }
        }
    }
}

/** The actions of one certificate; each change goes through [proGate] and then asks [onAsk]. */
@Composable
internal fun CertificateSheet(certificate: NasCertificate, others: List<NasCertificate>, proGate: ProGate, onAsk: (CertificateAsk) -> Unit, onDismiss: () -> Unit) {
    val pro = !proGate.unlocked
    val ask = { next: CertificateAsk -> { proGate { onAsk(next) } } }
    ActionSheet(
        title = certificate.commonName.ifEmpty { certificate.description },
        subtitle = certificate.description.ifEmpty { null },
        actions = buildList {
            if (certificate.canRenew) add(SheetAction(stringResource(R.string.certificates_renew), pro = pro, onClick = ask(CertificateAsk.Renew(certificate))))
            if (!certificate.isDefault) add(SheetAction(stringResource(R.string.certificates_make_default), pro = pro, onClick = ask(CertificateAsk.MakeDefault(certificate))))
            add(SheetAction(stringResource(R.string.certificates_describe), pro = pro, onClick = ask(CertificateAsk.Describe(certificate))))
            if (others.any { it.services.isNotEmpty() }) {
                add(SheetAction(stringResource(R.string.certificates_assign), pro = pro, onClick = ask(CertificateAsk.Assign(certificate))))
            }
            if (!certificate.isDefault) add(SheetAction(stringResource(R.string.certificates_delete), danger = true, pro = pro, onClick = ask(CertificateAsk.Delete(certificate))))
        },
        onDismiss = onDismiss,
    )
}

/** The dialog of [ask]; each one confirms before anything changes on the NAS. */
@Composable
internal fun CertificateDialog(ask: CertificateAsk, state: SecurityUiState, viewModel: SecurityViewModel, onDone: () -> Unit) {
    val cancel = stringResource(DesignR.string.action_cancel)
    when (ask) {
        CertificateAsk.New -> LetsEncryptDialog(state.letsEncryptEmails, onCreate = { domain, aliases, email, description, asDefault ->
            viewModel.createLetsEncrypt(domain, aliases, email, description, asDefault)
            onDone()
        }, onDismiss = onDone)
        is CertificateAsk.Renew -> ConfirmDialog(
            title = stringResource(R.string.certificates_renew_title, ask.certificate.commonName),
            body = stringResource(if (ask.certificate.letsEncrypt) R.string.certificates_renew_le_body else R.string.certificates_renew_body),
            confirm = stringResource(R.string.certificates_renew),
            dismiss = cancel,
            onConfirm = {
                viewModel.renew(ask.certificate)
                onDone()
            },
            onDismiss = onDone,
        )
        is CertificateAsk.MakeDefault -> ConfirmDialog(
            title = stringResource(R.string.certificates_make_default_title, ask.certificate.commonName),
            body = stringResource(R.string.certificates_make_default_body),
            confirm = stringResource(R.string.certificates_make_default),
            dismiss = cancel,
            onConfirm = {
                viewModel.makeDefault(ask.certificate)
                onDone()
            },
            onDismiss = onDone,
        )
        is CertificateAsk.Describe -> {
            var text by rememberSaveable { mutableStateOf(ask.certificate.description) }
            ConfirmDialog(
                title = stringResource(R.string.certificates_describe),
                body = null,
                confirm = stringResource(R.string.certificates_save),
                dismiss = cancel,
                onConfirm = {
                    viewModel.describe(ask.certificate, text)
                    onDone()
                },
                onDismiss = onDone,
            ) {
                SolarisField(text, { text = it.take(DESCRIPTION_MAX) }, label = stringResource(R.string.certificates_description))
            }
        }
        is CertificateAsk.Assign -> {
            // Every service another certificate serves, with that certificate: a tap moves it here.
            val target = ask.certificate
            val services = state.certificates.orEmpty().filter { it.id != target.id }.flatMap { owner -> owner.services.map { it to owner } }
            ActionSheet(
                title = stringResource(R.string.certificates_assign_title, target.commonName),
                subtitle = stringResource(R.string.certificates_assign_body),
                actions = services.map { (service, owner) ->
                    SheetAction(stringResource(R.string.certificates_assign_row, service.name, owner.commonName)) {
                        viewModel.assign(service, owner, target)
                        onDone()
                    }
                },
                onDismiss = onDone,
            )
        }
        is CertificateAsk.Delete -> ConfirmDialog(
            title = stringResource(R.string.certificates_delete_title, ask.certificate.commonName),
            body = stringResource(
                if (ask.certificate.services.isEmpty()) R.string.certificates_delete_body else R.string.certificates_delete_used_body,
            ),
            confirm = stringResource(R.string.certificates_delete),
            dismiss = cancel,
            onConfirm = {
                viewModel.deleteCertificate(ask.certificate)
                onDone()
            },
            onDismiss = onDone,
            danger = true,
        )
    }
}

/**
 * A new certificate from Let's Encrypt: the domain, more names ("*.example.com" too), the e-mail
 * address for Let's Encrypt's notices, a description, and whether it becomes the default.
 */
@Composable
private fun LetsEncryptDialog(
    emails: List<String>,
    onCreate: (domain: String, aliases: List<String>, email: String, description: String, asDefault: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var domain by rememberSaveable { mutableStateOf("") }
    var aliases by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf(emails.firstOrNull().orEmpty()) }
    var description by rememberSaveable { mutableStateOf("") }
    var asDefault by rememberSaveable { mutableStateOf(false) }
    val names = aliases.split(' ', ',', ';', '\n').map(String::trim).filter(String::isNotEmpty)
    val valid = looksLikeDomain(domain.trim()) && names.all(::looksLikeDomain) && '@' in email && '.' in email.substringAfter('@')
    ConfirmDialog(
        title = stringResource(R.string.certificates_new),
        body = stringResource(R.string.certificates_new_body),
        confirm = stringResource(R.string.certificates_create),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = { if (valid) onCreate(domain.trim(), names, email.trim(), description.trim(), asDefault) },
        onDismiss = onDismiss,
    ) {
        SolarisField(
            domain,
            { domain = it.trim() },
            label = stringResource(R.string.certificates_domain),
            placeholder = stringResource(R.string.certificates_domain_hint),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        SolarisField(
            aliases,
            { aliases = it },
            label = stringResource(R.string.certificates_aliases),
            placeholder = stringResource(R.string.certificates_aliases_hint),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        SolarisField(
            email,
            { email = it.trim() },
            label = stringResource(R.string.certificates_email),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Email),
        )
        SolarisField(description, { description = it.take(DESCRIPTION_MAX) }, label = stringResource(R.string.certificates_description))
        DialogCard { ToggleRow(stringResource(R.string.certificates_as_default), checked = asDefault, onCheckedChange = { asDefault = it }) }
    }
}

private const val DESCRIPTION_MAX = 128

/** A domain name as Let's Encrypt takes one, "*." in front allowed. */
internal fun looksLikeDomain(text: String): Boolean = DOMAIN.matches(text)

private val DOMAIN = Regex("""(\*\.)?([A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?\.)+[A-Za-z]{2,63}""")

private fun dayText(seconds: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(seconds * 1000))
