package com.elg.studly.adapters.primary.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.elg.studly.R
import com.elg.studly.domain.model.DisplayOptions
import com.elg.studly.domain.model.Grade
import com.elg.studly.domain.model.getEstimationRangeFromLetter
import com.elg.studly.domain.model.getGradeLetterFromValue
import com.elg.studly.domain.model.isExcludedFromAverage
import com.elg.studly.domain.model.isNotCounted
import com.elg.studly.domain.model.toGradeSummary

@Composable
internal fun GradeCard(
    grade: Grade,
    showGradeLetters: Boolean = false,
    estimateGrades: Boolean = false,
    compact: Boolean = false,
    onOpen: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography
    val title = grade.courseName.ifBlank { grade.subject }.orUntitled()
    val letter = grade.gradeLetter
    val score = when {
        grade.value != null -> stringResource(
            R.string.grades_value_format, formatNumber(grade.value), formatNumber(grade.scale)
        ) + if (showGradeLetters) grade.getGradeLetterFromValue()?.let { " ($it)" }.orEmpty() else ""
        letter != null -> letter
        else -> stringResource(R.string.grades_no_grade)
    }
    val coefficient = if (grade.isNotCounted()) stringResource(R.string.grades_not_counted)
        else stringResource(R.string.grades_coefficient) + " " + formatNumber(grade.coefficient)
    val color = gradeColor(grade.value, grade.scale)
    CardSurface(if (onOpen == null) Modifier else Modifier.clickable(onClick = onOpen)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stacked = maxWidth < 260.dp * LocalDensity.current.fontScale
                FlowRow(
                    Modifier.fillMaxWidth(),
                    maxItemsInEachRow = if (stacked) 1 else 2,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = style.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (grade.subject.isNotBlank() && grade.subject != title) {
                            Text(grade.subject, style = style.bodyMedium, color = colors.onSurfaceVariant)
                        }
                    }
                    Surface(shape = MaterialTheme.shapes.medium, color = color.copy(alpha = 0.1f)) {
                        Text(
                            score, Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = if (grade.value == null) style.labelLarge else style.titleMedium,
                            fontWeight = FontWeight.Bold, color = color
                        )
                    }
                }
            }
            if (grade.value == null && estimateGrades && letter != null) {
                getEstimationRangeFromLetter(letter)?.let {
                    Text(stringResource(R.string.grades_estimate_range, it), style = style.bodyMedium)
                }
            }
            Text(
                if (compact) coefficient else listOfNotNull(
                    coefficient, grade.date?.let { formatDate(it) }, grade.period?.takeIf(String::isNotBlank)
                )
                    .joinToString("  ·  "),
                style = style.bodySmall, color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun GradeSummaryCard(
    grades: List<Grade>,
    allGrades: List<Grade> = grades,
    display: DisplayOptions = DisplayOptions(),
    simulated: Boolean = false
) {
    val summary = remember(grades) { grades.toGradeSummary() }
    val colors = MaterialTheme.colorScheme
    val style = MaterialTheme.typography
    CardSurface {
        Surface(color = colors.primaryContainer.copy(alpha = 0.45f)) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.grades_summary_title), style = style.titleMedium)
                    if (summary.gradedCount > 0) {
                        Text(stringResource(R.string.grades_weighted_average), style = style.bodySmall)
                    }
                    if (simulated) Text(
                        stringResource(R.string.grades_simulated_summary),
                        color = colors.primary, style = style.labelLarge
                    )
                }
                if (summary.gradedCount > 0) {
                    Text(
                        formatNumber(summary.weightedAverage),
                        color = colors.onSurface, style = style.headlineLarge, fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (summary.gradedCount == 0) {
                Text(stringResource(R.string.grades_no_grade), color = colors.onSurfaceVariant)
            } else if (!display.hideGradeBreakdown || !display.hideGpa) {
                GradeBreakdown(allGrades, summary.gpa, display)
                HorizontalDivider(color = colors.outlineVariant)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.grades_count), Modifier.weight(1f),
                    color = colors.onSurfaceVariant, style = style.bodySmall
                )
                Text(summary.gradedCount.toString(), style = style.labelLarge)
            }
            if (summary.incomplete) {
                Text(
                    stringResource(R.string.grades_summary_incomplete),
                    style = style.bodySmall, color = colors.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun GradeBreakdown(grades: List<Grade>, gpa: Double?, display: DisplayOptions) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 260.dp * LocalDensity.current.fontScale) 1 else 3
        FlowRow(
            Modifier.fillMaxWidth(), maxItemsInEachRow = columns,
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!display.hideGradeBreakdown) {
                val (cc, exam) = remember(grades) {
                    fun average(token: String) = grades.filter { token in it.id && !it.isExcludedFromAverage() }
                        .mapNotNull { it.value }.takeIf { it.isNotEmpty() }?.average()
                    average("-cc-") to average("-exam")
                }
                GradeMetric(R.string.grades_cc_average, cc, gradeColor(cc, 20.0), Modifier.weight(1f))
                GradeMetric(R.string.grades_exam_title, exam, gradeColor(exam, 20.0), Modifier.weight(1f))
            }
            if (!display.hideGpa) {
                GradeMetric(R.string.grades_gpa, gpa, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun GradeMetric(@StringRes label: Int, value: Double?, color: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(label), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value?.let { formatNumber(it) } ?: stringResource(R.string.grades_no_grade),
            style = if (value == null) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleLarge,
            color = color, fontWeight = FontWeight.SemiBold
        )
    }
}
