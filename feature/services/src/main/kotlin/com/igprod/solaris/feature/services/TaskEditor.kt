package com.igprod.solaris.feature.services

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.component.DayChips
import com.igprod.solaris.core.designsystem.component.GlassButton
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.GradientButton
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SkeletonButton
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.TaskDraft
import com.igprod.solaris.core.dsm.TaskRepeat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.igprod.solaris.core.designsystem.R as DesignR

/** Runs again in the day: never, or every 5 or 15 minutes, every hour or every 6 hours. */
private enum class TaskEvery(@StringRes val label: Int, val minutes: Int, val hours: Int) {
    Never(R.string.tasks_every_never, 0, 0),
    FiveMinutes(R.string.tasks_every_5_min, 5, 0),
    QuarterHour(R.string.tasks_every_15_min, 15, 0),
    Hour(R.string.tasks_every_hour, 0, 1),
    SixHours(R.string.tasks_every_6_hours, 0, 6),
    ;

    companion object {
        fun of(draft: TaskDraft): TaskEvery =
            entries.firstOrNull { it.minutes == draft.everyMinutes && it.hours == draft.everyHours } ?: Never
    }
}

/** DSM writes a task's date as `2026/12/3`. */
private fun dsmDate(date: LocalDate): String = "${date.year}/${date.monthValue}/${date.dayOfMonth}"

private fun localDate(text: String): LocalDate? = text.split('/').mapNotNull { it.trim().toIntOrNull() }
    .takeIf { it.size == 3 }
    ?.let { (year, month, day) -> runCatching { LocalDate.of(year, month, day) }.getOrNull() }

private fun twoDigits(value: Int): String = value.toString().padStart(2, '0')

/**
 * Create or change a script task, as DSM's Task Scheduler does: its name, the script, on or off,
 * and when it runs (every day, on chosen days or from a date; at a time; again every few minutes or
 * hours until a last hour). The task runs as the signed-in account.
 */
@Composable
internal fun TaskEditorPage(
    editing: TaskEditing,
    contentPadding: PaddingValues,
    onSave: (TaskDraft) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val draft = editing.draft
    SolarisPage(
        stringResource(if (draft == null || draft.isNew) R.string.tasks_new else R.string.tasks_edit),
        onBack = onClose,
        modifier = modifier,
        contentPadding = contentPadding,
    ) {
        Spacer(Modifier.height(18.dp))
        when {
            draft == null && editing.failure != null -> MessageCard(
                failureText(editing.failure),
                action = stringResource(DesignR.string.action_cancel),
                onAction = onClose,
            )
            draft == null -> LoadingRows(stringResource(R.string.tasks_editor_loading))
            else -> TaskForm(draft, editing, onSave)
        }
        Spacer(Modifier.height(120.dp))
    }
}

@Composable
private fun TaskForm(draft: TaskDraft, editing: TaskEditing, onSave: (TaskDraft) -> Unit) {
    var name by rememberSaveable { mutableStateOf(draft.name) }
    var script by rememberSaveable { mutableStateOf(draft.script) }
    var enabled by rememberSaveable { mutableStateOf(draft.enabled) }
    var repeat by rememberSaveable { mutableStateOf(draft.repeat) }
    // Days as "1,5": a plain text survives a rotation; 0 is Sunday, as DSM counts.
    var days by rememberSaveable { mutableStateOf(draft.days.ifEmpty { setOf(LocalDate.now().dayOfWeek.value % 7) }.sorted().joinToString(",")) }
    var date by rememberSaveable { mutableStateOf(localDate(draft.date) ?: LocalDate.now()) }
    var hour by rememberSaveable { mutableIntStateOf(draft.hour) }
    var minute by rememberSaveable { mutableIntStateOf(draft.minute) }
    var every by rememberSaveable { mutableStateOf(TaskEvery.of(draft)) }
    var until by rememberSaveable { mutableIntStateOf(draft.untilHour.coerceAtLeast(draft.hour)) }
    var problem by rememberSaveable { mutableStateOf<Int?>(null) }
    val chosenDays = days.split(',').mapNotNull { it.toIntOrNull() }.toSet()
    val inset = Modifier.padding(horizontal = 10.5.dp)

    SolarisField(name, { name = it }, stringResource(R.string.tasks_name), inset, placeholder = stringResource(R.string.tasks_name_hint))
    Text(
        stringResource(R.string.tasks_runs_as, draft.owner),
        style = SolarisType.ReadingLabel,
        color = SolarisColors.InkSecondary,
        modifier = Modifier.padding(start = 14.dp, top = 8.dp),
    )
    Spacer(Modifier.height(12.dp))
    GlassCard { ToggleRow(stringResource(R.string.tasks_enabled), checked = enabled, onCheckedChange = { enabled = it }) }

    SectionLabel(stringResource(R.string.tasks_section_schedule))
    SolarisChipTabs(
        tabs = listOf(R.string.tasks_repeat_daily, R.string.tasks_repeat_weekly, R.string.tasks_repeat_once).map { stringResource(it) },
        selected = repeat.ordinal,
        onSelect = { repeat = TaskRepeat.entries[it] },
        modifier = inset,
        equalWidths = true,
        textStyle = SolarisType.ChipSmall,
    )
    Spacer(Modifier.height(10.dp))
    when (repeat) {
        TaskRepeat.Weekly -> {
            DayChips(chosenDays, { day ->
                days = (if (day in chosenDays) chosenDays - day else chosenDays + day).sorted().joinToString(",")
            }, Modifier.padding(horizontal = 10.5.dp))
            Spacer(Modifier.height(10.dp))
        }
        TaskRepeat.Once -> Stepper(
            stringResource(R.string.tasks_first_day),
            date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
            onLess = { date = date.minusDays(1) },
            onMore = { date = date.plusDays(1) },
        )
        TaskRepeat.Daily -> Unit
    }
    Stepper(stringResource(R.string.tasks_hour), twoDigits(hour), onLess = { hour = (hour + 23) % 24 }, onMore = { hour = (hour + 1) % 24 })
    Stepper(stringResource(R.string.tasks_minute), twoDigits(minute), onLess = { minute = (minute + 55) % 60 }, onMore = { minute = (minute + 5) % 60 })

    SectionLabel(stringResource(R.string.tasks_section_repeat))
    SolarisChipTabs(
        tabs = TaskEvery.entries.map { stringResource(it.label) },
        selected = every.ordinal,
        onSelect = { every = TaskEvery.entries[it] },
        modifier = inset,
        equalWidths = true,
        textStyle = SolarisType.ChipSmall,
    )
    if (every != TaskEvery.Never) {
        Spacer(Modifier.height(10.dp))
        Stepper(
            stringResource(R.string.tasks_last_run),
            "${twoDigits(until)}:${twoDigits(minute)}",
            onLess = { until = (until - 1).coerceAtLeast(hour) },
            onMore = { until = (until + 1).coerceAtMost(23) },
        )
    }

    SectionLabel(stringResource(R.string.tasks_section_script))
    SolarisField(script, { script = it }, stringResource(R.string.tasks_script), inset, placeholder = stringResource(R.string.tasks_script_hint), lines = 6)

    problem?.let {
        Spacer(Modifier.height(10.dp))
        Text(stringResource(it), style = SolarisType.ReadingLabel, color = SolarisColors.BadgeRed, modifier = Modifier.padding(start = 14.dp))
    }
    editing.failure?.let {
        Spacer(Modifier.height(10.dp))
        MessageCard(stringResource(R.string.tasks_save_failed, failureText(it)))
    }
    Spacer(Modifier.height(16.dp))
    if (editing.saving) {
        SkeletonButton(inset)
    } else {
        GradientButton(
            stringResource(R.string.tasks_save),
            onClick = {
                problem = when {
                    name.isBlank() -> R.string.tasks_name_needed
                    script.isBlank() -> R.string.tasks_script_needed
                    repeat == TaskRepeat.Weekly && chosenDays.isEmpty() -> R.string.tasks_days_needed
                    else -> null
                }
                if (problem == null) {
                    onSave(
                        draft.edited(
                            name = name.trim(),
                            enabled = enabled,
                            script = script,
                            repeat = repeat,
                            days = chosenDays,
                            date = dsmDate(date),
                            hour = hour,
                            minute = minute,
                            everyMinutes = every.minutes,
                            everyHours = every.hours,
                            untilHour = until.coerceAtLeast(hour),
                        ),
                    )
                }
            },
            modifier = inset.fillMaxWidth(),
        )
    }
}

/** A value with a smaller and a larger step on each side, in the page's glass buttons. */
@Composable
private fun Stepper(label: String, value: String, onLess: () -> Unit, onMore: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = SolarisType.RowBody, color = SolarisColors.Ink, modifier = Modifier.weight(1f))
        // The glass buttons fill their width, so each gets a fixed one here.
        GlassButton("−", onLess, Modifier.width(52.dp))
        Text(
            value,
            style = SolarisType.RowBody,
            color = SolarisColors.Ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 96.dp).padding(horizontal = 6.dp),
        )
        GlassButton("+", onMore, Modifier.width(52.dp))
    }
}
