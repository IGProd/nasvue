package com.igprod.solaris.feature.storage

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.igprod.solaris.core.designsystem.component.GlassDefaults
import com.igprod.solaris.core.designsystem.component.GlassSurface
import com.igprod.solaris.core.designsystem.component.ProgressLine
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType

/**
 * The uploads and downloads under way, over every page but Files: the file moving,
 * how far it is and how many wait; a tap opens Files on its Transfers tab.
 */
@Composable
fun TransfersPill(visible: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val transfers by remember(context) { FileTransfers.get(context) }.transfers.collectAsStateWithLifecycle()
    val active = transfers.filter { it.kind != TransferKind.Open && !it.finished }
    // The last transfers stay drawn while the pill fades out.
    var shown by remember { mutableStateOf(active) }
    LaunchedEffect(active) { if (active.isNotEmpty()) shown = active }
    AnimatedVisibility(
        visible = visible && active.isNotEmpty(),
        modifier = modifier,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
    ) {
        val list = active.ifEmpty { shown }
        val moving = list.firstOrNull { it.state == TransferState.Running } ?: list.firstOrNull() ?: return@AnimatedVisibility
        val fraction = moving.size?.takeIf { it > 0 }?.let { (moving.done.toFloat() / it).coerceIn(0f, 1f) }
        val upload = moving.kind == TransferKind.Upload
        val name = if (fraction == null) moving.name else stringResource(R.string.transfers_current, moving.name, (fraction * 100).toInt())
        GlassSurface(
            Modifier.widthIn(max = 320.dp),
            shape = RoundedCornerShape(20.dp),
            fill = GlassDefaults.PaleFill,
            shadowRadius = 10.dp,
            shadowOffset = 3.dp,
            shadowAlpha = 0.2f,
        ) {
            Column(
                Modifier
                    .width(IntrinsicSize.Max)
                    .clickable(role = Role.Button, onClick = FilesStart::showTransfers)
                    .padding(start = 14.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (upload) SolarisIcons.ArrowUp else SolarisIcons.ArrowDown,
                        contentDescription = null,
                        tint = if (upload) SolarisColors.Upload else SolarisColors.Download,
                        modifier = Modifier.size(16.dp, 18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (list.size > 1) stringResource(R.string.transfers_pill_more, name, list.size - 1) else name,
                        style = SolarisType.CardLine,
                        color = SolarisColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                ProgressLine(fraction, Modifier.fillMaxWidth())
            }
        }
    }
}
