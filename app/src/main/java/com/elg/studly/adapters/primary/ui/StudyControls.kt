package com.elg.studly.adapters.primary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.elg.studly.R
import com.elg.studly.domain.model.Absence

@Composable
internal fun StudyPeriod(
    years: List<String>,
    year: String?,
    semesters: List<String>?,
    semester: String?,
    onYear: (String?) -> Unit,
    onSemester: (String?) -> Unit
) {
    val all = stringResource(R.string.common_all)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        FlowRow(
            maxItemsInEachRow = if (maxWidth < 304.dp * LocalDensity.current.fontScale) 1 else 2,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CourseFilter(
                Modifier.weight(1f), listOf(null) + years, year ?: all,
                caption = R.string.profile_year, onSelect = onYear
            )
            if (!semesters.isNullOrEmpty()) {
                CourseFilter(
                    Modifier.weight(1f), listOf(null) + semesters, semester ?: all,
                    caption = R.string.study_semester, onSelect = onSemester
                )
            }
        }
    }
}

@Composable
internal fun StudySections(
    labels: List<Int>,
    selected: Int,
    counts: List<Int>? = null,
    onSelect: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceContainer, shape = MaterialTheme.shapes.large) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(4.dp)) {
            val stacked = maxWidth < (labels.size * 90).dp * LocalDensity.current.fontScale
            FlowRow(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                maxItemsInEachRow = if (stacked) 1 else labels.size,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                labels.forEachIndexed { index, label ->
                    val active = label == selected
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.medium,
                        color = if (active) colors.primary else colors.surfaceContainer,
                        contentColor = if (active) colors.onPrimary else colors.onSurfaceVariant
                    ) {
                        Column(
                            modifier = Modifier.selectable(active, role = Role.Tab) { onSelect(label) }
                                .heightIn(min = 48.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            counts?.let {
                                Text(it[index].toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                stringResource(label),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AbsenceOverview(absences: List<Absence>, status: Boolean?, onSelect: (Boolean?) -> Unit) {
    val justified = absences.count { it.justified }
    val labels = listOf(R.string.absence_all, R.string.absence_excused, R.string.absence_pending)
    val filters = listOf(null, true, false)
    StudySections(
        labels = labels,
        selected = labels[filters.indexOf(status)],
        counts = listOf(absences.size, justified, absences.size - justified)
    ) { onSelect(filters[labels.indexOf(it)]) }
}

@Composable
internal fun GradeSections(annualReview: Boolean, onSelect: (Boolean) -> Unit) {
    StudySections(
        listOf(R.string.grades_courses, R.string.grades_year),
        if (annualReview) R.string.grades_year else R.string.grades_courses
    ) { onSelect(it == R.string.grades_year) }
}

@Composable
internal fun GradeSimulationControl(enabled: Boolean, onToggle: (Boolean) -> Unit, onReset: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        SwitchRow(R.string.grades_simulation_title, enabled, onToggle)
        if (enabled) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.grades_simulation_hint),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { confirming = true }) {
                    Text(stringResource(R.string.grades_simulation_reset), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.grades_reset_question)) },
            text = { Text(stringResource(R.string.grades_reset_detail)) },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.action_cancel)) }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onReset()
                }) { Text(stringResource(R.string.action_confirm)) }
            }
        )
    }
}
