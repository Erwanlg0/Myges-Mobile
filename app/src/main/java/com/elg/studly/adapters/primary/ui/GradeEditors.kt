package com.elg.studly.adapters.primary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.elg.studly.R
import com.elg.studly.domain.model.Grade

@Composable
internal fun SimulationFields(
    grade: Grade,
    coursework: List<Grade>,
    exam: Grade?,
    extraCount: Int,
    scores: Map<String, Double>,
    resetVersion: Int,
    onAdd: () -> Unit,
    onDelete: (String) -> Unit,
    onChange: (String, Double?) -> Unit
) {
    Text(
        stringResource(R.string.grades_simulation_detail),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    CompactCard {
        ResultHeading(Icons.AutoMirrored.Rounded.FactCheck, stringResource(R.string.grades_cc_title))
        coursework.forEach { item ->
            key(item.id) { ScoreEditor(item, resetVersion, onChange) }
        }
        key(extraCount) {
            repeat(extraCount) { index ->
                val id = "${grade.id}-cc-sim-$index"
                val item = grade.copy(
                    id = id,
                    subject = stringResource(R.string.grades_cc_number, coursework.size + index + 1),
                    value = scores[id], scale = grade.scale ?: 20.0
                )
                Row(
                    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ScoreEditor(item, resetVersion, onChange, Modifier.weight(1f))
                    IconButton(onClick = { onDelete(id) }) {
                        Icon(
                            Icons.Rounded.Delete, stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
        OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Add, null, Modifier.padding(end = 6.dp).size(18.dp))
            Text(stringResource(R.string.grades_add_cc))
        }
    }
    CompactCard {
        ResultHeading(Icons.Rounded.School, stringResource(R.string.grades_exam_title))
        val id = "${grade.id}-exam"
        val item = exam ?: grade.copy(
            id = id, subject = stringResource(R.string.grades_exam_title),
            value = scores[id] ?: grade.value.takeIf { coursework.isEmpty() },
            scale = grade.scale ?: 20.0
        )
        ScoreEditor(item, resetVersion, onChange)
    }
}

@Composable
internal fun ScoreEditor(
    grade: Grade,
    resetVersion: Int,
    onChange: (String, Double?) -> Unit,
    modifier: Modifier = Modifier
) {
    val initial = formatNumber(grade.value)
    var input by rememberSaveable(grade.id, resetVersion) { mutableStateOf(initial) }
    OutlinedTextField(
        value = input,
        onValueChange = { value ->
            input = value
            val score = value.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0.0 }
            onChange(grade.id, score)
        },
        label = { Text(grade.subject.ifBlank { stringResource(R.string.grades_average) }) },
        suffix = { grade.scale?.let { Text(stringResource(R.string.grades_scale, formatNumber(it))) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth().testTag("grade-${grade.id}")
    )
}

@Composable
internal fun BlockEditor(initial: String, onChange: (String) -> Unit, onDismiss: () -> Unit) {
    var draft by rememberSaveable(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.grades_block)) },
        text = {
            OutlinedTextField(
                value = draft, onValueChange = { draft = it },
                placeholder = { Text(stringResource(R.string.grades_block_unassigned)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true, modifier = Modifier.fillMaxWidth().testTag("grade-block")
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
        confirmButton = {
            TextButton(onClick = {
                onChange(draft.trim())
                onDismiss()
            }) { Text(stringResource(R.string.action_confirm)) }
        }
    )
}

// Extra CC keys are positional. Move later entries, including empty slots, after deletion.
internal fun Map<String, Double>.removeSimulatedCc(
    courseId: String,
    removedId: String,
    count: Int
): Map<String, Double> {
    val prefix = "$courseId-cc-sim-"
    val index = removedId.removePrefix(prefix).toIntOrNull() ?: return this
    if (!removedId.startsWith(prefix) || index !in 0 until count) return this
    val updated = toMutableMap()
    for (i in index until count - 1) {
        val next = this["$prefix${i + 1}"]
        if (next == null) updated.remove("$prefix$i") else updated["$prefix$i"] = next
    }
    updated.remove("$prefix${count - 1}")
    return updated
}
