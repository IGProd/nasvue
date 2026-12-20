package com.igprod.solaris.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType

/**
 * One container, project, image, task or download: its art, name, lines and state, with the action it
 * most likely needs. [progress] (0 to 1) draws how far it went; [busy] draws work of unknown length.
 */
@Composable
fun ItemCard(
    @DrawableRes art: Int,
    title: String,
    lines: List<String>,
    status: Pair<String, Boolean>?,
    busy: Boolean,
    onClick: () -> Unit,
    pill: Pair<String, () -> Unit>? = null,
    progress: Float? = null,
    /** The lines a long title, or a long line, may take before it is cut. */
    maxLines: Int = 1,
) {
    GlassCard {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = 12.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtIcon(art, 50.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = SolarisType.NoticeTitle, color = SolarisColors.Ink, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
                    lines.filter { it.isNotBlank() }.forEach { line ->
                        Spacer(Modifier.height(3.dp))
                        Text(line, style = SolarisType.NoticeBody, color = SolarisColors.InkSecondary, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
                    }
                    if (status != null) {
                        Spacer(Modifier.height(7.dp))
                        StatusPill(status.first, status.second)
                    }
                }
                if (pill != null) {
                    Spacer(Modifier.width(10.dp))
                    ActionPill(pill.first, pill.second)
                }
            }
            if (busy || progress != null) {
                Spacer(Modifier.height(10.dp))
                ProgressLine(if (busy) null else progress)
            }
        }
    }
}
