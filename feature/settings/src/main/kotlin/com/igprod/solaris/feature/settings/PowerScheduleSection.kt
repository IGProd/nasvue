package com.igprod.solaris.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.component.ActionSheet
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.DayChips
import com.igprod.solaris.core.designsystem.component.DialogCard
import com.igprod.solaris.core.designsystem.component.DialogNote
import com.igprod.solaris.core.designsystem.component.FlatGlassButton
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SheetAction
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisSwitch
import com.igprod.solaris.core.designsystem.component.StepperRow
import com.igprod.solaris.core.designsystem.component.dayName
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.MAX_POWER_TASKS
import com.igprod.solaris.core.model.PowerTask
import com.igprod.solaris.core.model.clashes
import com.igprod.solaris.core.pro.rememberProGate
import com.igprod.solaris.core.designsystem.R as DesignR

/** The editor's index for a time not in the list yet. */
private const val NEW_TASK = -1

/** A new time starts on every day at 08:00; DSM's page starts at midnight, rarely the wanted time. */
private const val NEW_TASK_HOUR = 8

private val EveryDay = (0..6).toSet()
private val WorkDays = setOf(1, 2, 3, 4, 5)
private val Weekend = setOf(0, 6)

/**
 * Settings > Power schedule, as Control Panel > Hardware & Power lists it: the times the NAS starts and
 * shuts down by itself. The list is free; adding, changing, turning off or removing a time is Pro.
 * Each change saves the whole schedule, as DSM's page does.
 */
@Composable
internal fun PowerScheduleSection(tasks: List<PowerTask>, saving: Boolean, onSave: (List<PowerTask>) -> Unit) {
    val proGate = rememberProGate()
    var picked by rememberSaveable { mutableStateOf<Int?>(null) }
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }

    SectionLabel(stringResource(R.string.schedule_title))
    GlassCard {
        Column {
            if (tasks.isEmpty()) {
                Text(
                    stringResource(R.string.schedule_empty),
                    style = SolarisType.CardLine,
                    color = SolarisColors.InkSecondary,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                )
            }
            tasks.forEachIndexed { index, task ->
                if (index > 0) RowDivider()
                TaskRow(
                    task,
                    saving,
                    onClick = { picked = index },
                    onToggle = { on -> proGate { onSave(tasks.replaced(index, task.copy(enabled = on))) } },
                )
            }
        }
    }
    if (tasks.size < MAX_POWER_TASKS) {
        Spacer(Modifier.height(10.dp))
        FlatGlassButton(
            stringResource(R.string.schedule_add),
            onClick = { if (!saving) proGate { editing = NEW_TASK } },
            modifier = Modifier.padding(horizontal = 10.5.dp),
        )
    }

    picked?.let(tasks::getOrNull)?.let { task ->
        val index = picked ?: return@let
        ActionSheet(
            title = timeTitle(task),
            subtitle = daysText(task.days),
            actions = listOf(
                SheetAction(stringResource(R.string.schedule_change), pro = !proGate.unlocked) { proGate { editing = index } },
                SheetAction(stringResource(R.string.schedule_remove), danger = true, pro = !proGate.unlocked) {
                    proGate { onSave(tasks.filterIndexed { i, _ -> i != index }) }
                },
            ),
            onDismiss = { picked = null },
        )
    }
    editing?.let { index ->
        val except = index.takeIf { it != NEW_TASK }
        PowerTaskDialog(
            task = except?.let(tasks::getOrNull),
            clashes = { tasks.clashes(it, except) },
            onSave = { task ->
                editing = null
                onSave(if (except == null) tasks + task else tasks.replaced(except, task))
            },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun TaskRow(task: PowerTask, saving: Boolean, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(enabled = !saving, role = Role.Button, onClick = onClick)
            .padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                timeTitle(task),
                style = SolarisType.RowTitleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (task.enabled) SolarisColors.Ink else SolarisColors.InkMuted,
            )
            Spacer(Modifier.height(2.dp))
            Text(daysText(task.days), style = SolarisType.CardLine, color = SolarisColors.InkSecondary)
        }
        Spacer(Modifier.width(12.dp))
        // Dimmed while DSM saves the schedule.
        SolarisSwitch(task.enabled, onCheckedChange = { if (!saving) onToggle(it) }, modifier = Modifier.alpha(if (saving) 0.5f else 1f))
    }
}

/**
 * A new time ([task] null) or a change to [task]: start or shut down, the days, the hour and the minute
 * (5 minutes a step). [clashes] tells when another time falls on the same minute of a same day.
 */
@Composable
private fun PowerTaskDialog(task: PowerTask?, clashes: (PowerTask) -> Boolean, onSave: (PowerTask) -> Unit, onDismiss: () -> Unit) {
    var start by rememberSaveable { mutableStateOf(task?.start ?: true) }
    // Days as "1,5": a plain text survives a rotation; 0 is Sunday, as DSM counts.
    var days by rememberSaveable { mutableStateOf((task?.days ?: EveryDay).sorted().joinToString(",")) }
    var hour by rememberSaveable { mutableIntStateOf(task?.hour ?: NEW_TASK_HOUR) }
    var minute by rememberSaveable { mutableIntStateOf(task?.minute ?: 0) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val chosen = days.split(',').mapNotNull { it.toIntOrNull() }.toSet()
    val draft = PowerTask(start = start, enabled = task?.enabled ?: true, days = chosen, hour = hour, minute = minute)
    val clash = clashes(draft)

    ConfirmDialog(
        title = stringResource(if (task == null) R.string.schedule_new else R.string.schedule_edit),
        body = null,
        confirm = stringResource(R.string.schedule_save),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = {
            tried = true
            if (chosen.isNotEmpty() && !clash) onSave(draft)
        },
        onDismiss = onDismiss,
    ) {
        SolarisChipTabs(
            listOf(stringResource(R.string.schedule_start), stringResource(R.string.schedule_shut_down)),
            selected = if (start) 0 else 1,
            onSelect = { start = it == 0 },
            equalWidths = true,
        )
        DialogNote(stringResource(if (start) R.string.schedule_start_note else R.string.schedule_shut_down_note))
        DayChips(chosen, { day -> days = (if (day in chosen) chosen - day else chosen + day).sorted().joinToString(",") })
        DialogCard {
            Column {
                StepperRow(
                    stringResource(R.string.schedule_hour),
                    twoDigits(hour),
                    onLess = { hour = (hour + 23) % 24 },
                    onMore = { hour = (hour + 1) % 24 },
                    lessLabel = stringResource(R.string.schedule_hour_earlier),
                    moreLabel = stringResource(R.string.schedule_hour_later),
                )
                RowDivider()
                StepperRow(
                    stringResource(R.string.schedule_minute),
                    twoDigits(minute),
                    onLess = { minute = (minute + 55) % 60 },
                    onMore = { minute = (minute + 5) % 60 },
                    lessLabel = stringResource(R.string.schedule_minute_earlier),
                    moreLabel = stringResource(R.string.schedule_minute_later),
                )
            }
        }
        when {
            tried && chosen.isEmpty() -> DialogNote(stringResource(R.string.schedule_days_needed), error = true)
            clash -> DialogNote(stringResource(R.string.schedule_clash), error = true)
        }
    }
}

@Composable
private fun timeTitle(task: PowerTask): String = stringResource(
    if (task.start) R.string.schedule_start_at else R.string.schedule_shut_down_at,
    "${twoDigits(task.hour)}:${twoDigits(task.minute)}",
)

@Composable
private fun daysText(days: Set<Int>): String = when (days) {
    EveryDay -> stringResource(R.string.schedule_every_day)
    WorkDays -> stringResource(R.string.schedule_weekdays)
    Weekend -> stringResource(R.string.schedule_weekend)
    emptySet<Int>() -> stringResource(R.string.schedule_no_day)
    else -> days.sorted().joinToString(", ") { dayName(it) }
}

private fun twoDigits(value: Int): String = value.toString().padStart(2, '0')

private fun <T> List<T>.replaced(index: Int, item: T): List<T> = mapIndexed { i, old -> if (i == index) item else old }
