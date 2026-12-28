package com.elg.studly.adapters.primary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.elg.studly.R
import com.elg.studly.domain.model.AgendaMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields

@Composable
internal fun AgendaToolbar(
    mode: AgendaMode,
    date: LocalDate,
    connected: Boolean,
    onMode: (AgendaMode) -> Unit,
    onDate: (LocalDate) -> Unit,
    onConnect: () -> Unit,
    onSync: () -> Unit,
    onExport: () -> Unit,
    showWeekNumber: Boolean = false
) {
    CardSurface {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 300.dp * LocalDensity.current.fontScale
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f)) { AgendaModeSelector(mode, onMode) }
                if (mode != AgendaMode.List) {
                    val today = stringResource(R.string.agenda_today)
                    if (compact) {
                        IconButton(onClick = { onDate(LocalDate.now()) }) { Icon(Icons.Rounded.Today, today) }
                    } else {
                        TextButton(onClick = { onDate(LocalDate.now()) }) { Text(today) }
                    }
                }
                CalendarActions(connected, onConnect, onSync, onExport)
            }
        }
        if (mode != AgendaMode.List) {
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            PeriodNavigation(mode, date, showWeekNumber, onDate)
        }
    }
}

@Composable
private fun AgendaModeSelector(mode: AgendaMode, onMode: (AgendaMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = if (mode == AgendaMode.Week7) R.string.agenda_mode_week else mode.title
    Button(
        onClick = { open = true },
        contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
    ) {
        Text(stringResource(label), Modifier.weight(1f, fill = false))
        Icon(Icons.Rounded.ArrowDropDown, null)
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        AgendaMode.entries.forEach { option ->
            DropdownMenuItem(
                text = { Text(stringResource(option.title)) },
                onClick = {
                    open = false
                    onMode(option)
                }
            )
        }
    }
}

@Composable
private fun PeriodNavigation(mode: AgendaMode, date: LocalDate, showWeekNumber: Boolean, onDate: (LocalDate) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onDate(date.shift(mode, -1)) }) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_previous))
        }
        val period = periodLabel(mode, date)
        val label = if (showWeekNumber && (mode == AgendaMode.Grid || mode == AgendaMode.Week7)) {
            val week = stringResource(R.string.agenda_week_number, date.get(WeekFields.ISO.weekOfWeekBasedYear()))
            "$week · $period"
        } else period
        Text(
            label,
            Modifier.weight(1f),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        IconButton(onClick = { onDate(date.shift(mode, 1)) }) {
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, stringResource(R.string.cd_next))
        }
    }
}

@Composable
private fun CalendarActions(connected: Boolean, onConnect: () -> Unit, onSync: () -> Unit, onExport: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Rounded.MoreVert, stringResource(R.string.agenda_actions))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (!connected) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.agenda_connect_google)) },
                    leadingIcon = { Icon(Icons.Rounded.CalendarMonth, null) },
                    onClick = {
                        open = false
                        onConnect()
                    }
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.agenda_sync_calendar)) },
                leadingIcon = { Icon(Icons.Rounded.Sync, null) },
                onClick = {
                    open = false
                    onSync()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.agenda_sync_calendar_export)) },
                leadingIcon = { Icon(Icons.Rounded.Download, null) },
                onClick = {
                    open = false
                    onExport()
                }
            )
        }
    }
}

private fun LocalDate.shift(mode: AgendaMode, amount: Long): LocalDate = when (mode) {
    AgendaMode.Day -> plusDays(amount)
    AgendaMode.Grid, AgendaMode.Week7 -> plusWeeks(amount)
    AgendaMode.Month -> plusMonths(amount)
    AgendaMode.List -> this
}

@Composable
private fun periodLabel(mode: AgendaMode, date: LocalDate): String {
    val locale = currentJavaLocale()
    fun LocalDate.label(pattern: String) = format(DateTimeFormatter.ofPattern(pattern, locale))
    return when (mode) {
        AgendaMode.Day -> date.label("EEE d MMM yyyy")
        AgendaMode.Month -> date.label("MMMM yyyy")
        AgendaMode.Grid, AgendaMode.Week7 -> {
            val start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val end = start.plusDays(if (mode == AgendaMode.Grid) 4 else 6)
            val pattern = when {
                start.year != end.year -> "d MMM yyyy"
                start.month != end.month -> "d MMM"
                else -> "d"
            }
            "${start.label(pattern)} – ${end.label("d MMM yyyy")}"
        }
        AgendaMode.List -> ""
    }.replaceFirstChar { it.titlecase(locale) }
}
