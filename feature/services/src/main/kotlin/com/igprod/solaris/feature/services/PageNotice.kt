package com.igprod.solaris.feature.services

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.model.Failure

/**
 * A short message after an action on a package page (Antivirus, Storage Analyzer, Universal Search): [text] takes
 * [subject] first when there is one, then the failure's words when the action failed.
 */
data class PageNotice(@StringRes val text: Int, val subject: String? = null, val failure: Failure? = null)

@Composable
internal fun noticeText(notice: PageNotice): String {
    val args = listOfNotNull(notice.subject, notice.failure?.let { failureText(it) })
    return stringResource(notice.text, *args.toTypedArray())
}
