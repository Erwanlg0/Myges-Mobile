package com.elg.studly.adapters.primary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.elg.studly.R
import com.elg.studly.domain.model.Grade
import com.elg.studly.domain.model.isNotCounted

@Composable
internal fun GradeDetailsDialog(
    grade: Grade,
    components: List<Grade>,
    block: String,
    isMandatory: Boolean,
    simulationMode: Boolean,
    resetVersion: Int,
    extraCcCount: Int = 0,
    simulatedValues: Map<String, Double> = emptyMap(),
    onAddCc: () -> Unit = {},
    onDeleteCc: (String) -> Unit = {},
    onValueChange: (String, Double?) -> Unit,
    onBlockChange: (String) -> Unit,
    onMandatoryToggle: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val single = grade.id.contains("-cc-") || grade.id.contains("-exam")
    val coursework = if (single) emptyList() else components.filter {
        it.id.contains("-cc-") && !it.id.contains("-cc-sim-")
    }
    val exam = if (single) null else components.firstOrNull { it.id.contains("-exam") }
    DetailDialog(stringResource(R.string.grades_detail_title), onDismiss) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GradeOverview(grade, simulationMode)
            when {
                single && simulationMode -> ScoreEditor(grade, resetVersion, onValueChange)
                single -> Unit
                simulationMode -> SimulationFields(
                    grade, coursework, exam, extraCcCount, simulatedValues, resetVersion,
                    onAddCc, onDeleteCc, onValueChange
                )
                else -> AssessmentResults(coursework, exam)
            }
            if (!single) {
                CourseRequirements(block, isMandatory, onBlockChange, onMandatoryToggle)
            }
        }
    }
}

@Composable
private fun GradeOverview(grade: Grade, simulated: Boolean) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography
    val title = grade.courseName.ifBlank { grade.subject }.orUntitled()
    val coefficient = when {
        grade.isNotCounted() -> stringResource(R.string.grades_not_counted)
        grade.coefficient != null -> formatNumber(grade.coefficient)
        else -> null
    }
    val metadata = listOfNotNull(
        grade.period?.takeIf(String::isNotBlank),
        coefficient?.let { stringResource(R.string.grades_coefficient) + " " + it },
        grade.date?.let { formatDate(it) }
    )
    Surface(shape = MaterialTheme.shapes.large, color = colors.primaryContainer.copy(alpha = 0.55f)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (simulated) Text(
                stringResource(R.string.grades_simulated_summary),
                color = colors.primary, style = style.labelLarge, fontWeight = FontWeight.Bold
            )
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stacked = maxWidth < 268.dp * LocalDensity.current.fontScale || grade.value == null
                val name: @Composable () -> Unit = {
                    Text(title, Modifier.semantics { heading() }, style = style.titleLarge, fontWeight = FontWeight.Bold)
                    if (grade.subject.isNotBlank() && grade.subject != title) {
                        Text(grade.subject, color = colors.onSurfaceVariant, style = style.bodyMedium)
                    }
                }
                if (stacked) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        name()
                        MainScore(grade)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) { name() }
                        MainScore(grade)
                    }
                }
            }
            val scale = grade.scale
            val score = grade.value
            if (scale != null && scale > 0 && score != null) {
                LinearProgressIndicator(
                    progress = { (score / scale).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(), color = colors.primary,
                    trackColor = colors.primary.copy(alpha = 0.15f)
                )
            }
            if (metadata.isNotEmpty()) {
                Text(metadata.joinToString("  ·  "), style = style.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MainScore(grade: Grade) {
    val style = MaterialTheme.typography
    val color = MaterialTheme.colorScheme.primary
    if (grade.value == null) {
        Text(grade.gradeLetter ?: stringResource(R.string.grades_no_grade), style = style.titleLarge, color = color)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                formatNumber(grade.value), Modifier.alignByBaseline(),
                style = style.headlineLarge, fontWeight = FontWeight.Bold, color = color
            )
            grade.scale?.let {
                Text(stringResource(R.string.grades_scale, formatNumber(it)), Modifier.alignByBaseline(), style = style.titleSmall)
            }
        }
    }
}

@Composable
private fun AssessmentResults(coursework: List<Grade>, exam: Grade?) {
    if (coursework.isEmpty() && exam == null) {
        Text(
            stringResource(R.string.grades_no_breakdown), Modifier.padding(4.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (coursework.isNotEmpty()) {
        CompactCard {
            ResultHeading(Icons.AutoMirrored.Rounded.FactCheck, stringResource(R.string.grades_cc_title))
            coursework.forEach { AssessmentRow(it) }
            val scores = coursework.mapNotNull { it.value }
            if (scores.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.grades_cc_average), Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        stringResource(R.string.grades_value_format, formatNumber(scores.average()), formatNumber(20.0)),
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
    if (exam != null) {
        CompactCard {
            ResultHeading(Icons.Rounded.School, stringResource(R.string.grades_exam_title))
            AssessmentRow(exam)
        }
    }
}

@Composable
internal fun ResultHeading(icon: ImageVector, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(label, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun AssessmentRow(assessment: Grade) {
    val style = MaterialTheme.typography
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(assessment.subject.orUntitled(), style = style.bodyMedium)
            assessment.date?.let {
                Text(formatDate(it), style = style.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val value = assessment.value
        val score = when {
            value == null -> assessment.gradeLetter ?: stringResource(R.string.grades_no_grade)
            assessment.scale == null -> formatNumber(value)
            else -> stringResource(R.string.grades_value_format, formatNumber(value), formatNumber(assessment.scale))
        }
        Text(score, style = style.titleSmall, color = gradeColor(value, assessment.scale))
    }
}

@Composable
private fun CourseRequirements(
    block: String,
    mandatory: Boolean,
    onBlockChange: (String) -> Unit,
    onMandatoryToggle: (Boolean) -> Unit
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    CompactCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.grades_validation),
                Modifier.weight(1f), style = MaterialTheme.typography.titleMedium
            )
            TextButton(onClick = { editing = true }) {
                Text(
                    if (block.isBlank()) stringResource(R.string.grades_block_unassigned)
                    else stringResource(R.string.grades_block_prefix, block)
                )
                Icon(Icons.Rounded.Edit, null, Modifier.padding(start = 8.dp).size(16.dp))
            }
        }
        Row(
            Modifier.fillMaxWidth().toggleable(mandatory, role = Role.Checkbox, onValueChange = onMandatoryToggle),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.grades_mandatory_course), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Checkbox(checked = mandatory, onCheckedChange = null, modifier = Modifier.padding(10.dp))
        }
    }
    if (editing) BlockEditor(block, onBlockChange) { editing = false }
}
