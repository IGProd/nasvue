package com.igprod.solaris.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.igprod.solaris.core.designsystem.R
import com.igprod.solaris.core.model.Failure

/** One sentence that tells the owner why the NAS did not do what was asked. */
@Composable
fun failureText(failure: Failure): String = when (failure) {
    Failure.Offline -> stringResource(R.string.failure_offline)
    Failure.Denied -> stringResource(R.string.failure_denied)
    Failure.Missing -> stringResource(R.string.failure_missing)
    Failure.SignedOut -> stringResource(R.string.failure_signed_out)
    is Failure.Refused -> stringResource(R.string.failure_refused, failure.code)
    Failure.Unknown -> stringResource(R.string.failure_unknown)
}
