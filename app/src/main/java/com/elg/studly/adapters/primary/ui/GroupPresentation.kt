package com.elg.studly.adapters.primary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.elg.studly.R
import com.elg.studly.domain.model.DisplayOptions
import com.elg.studly.domain.model.ProjectGroup
import java.text.Collator

internal class GroupPresentation(
    val display: DisplayOptions,
    val capacity: Int?,
    private val year: String?,
    private val photos: MemberPhotos?
) {
    private val collator = if (display.sortGroupMembers) Collator.getInstance() else null

    fun members(group: ProjectGroup): List<String> =
        collator?.let { group.students.sortedWith(it) } ?: group.students

    fun photo(student: String) = photos?.find(student, year)
}

internal fun LazyListScope.groupItems(
    groups: List<ProjectGroup>,
    separateEmpty: Boolean,
    content: @Composable (ProjectGroup) -> Unit
) {
    fun section(title: Int?, entries: List<ProjectGroup>) {
        if (entries.isEmpty()) return
        if (title != null) item(key = title) {
            Text(
                stringResource(title, entries.size),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        items(entries, key = { it.id }) { content(it) }
    }
    if (separateEmpty) {
        val (occupied, empty) = groups.partition { it.students.isNotEmpty() }
        section(R.string.groups_with_members, occupied)
        section(R.string.groups_empty, empty)
    } else {
        section(null, groups)
    }
}

@Composable
internal fun GroupSize(group: ProjectGroup, presentation: GroupPresentation) {
    if (!presentation.display.showGroupSize) return
    val capacity = presentation.capacity
    Text(
        if (capacity != null && capacity > 0) {
            stringResource(R.string.group_capacity, group.students.size, capacity)
        } else {
            stringResource(R.string.group_size, group.students.size)
        },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
internal fun GroupRoster(group: ProjectGroup, presentation: GroupPresentation) {
    GroupSize(group, presentation)
    val members = presentation.members(group)
    if (members.isEmpty() || !presentation.display.projectMemberPhotos) {
        Text(
            members.joinToString(", ").ifBlank { stringResource(R.string.projects_group_empty) },
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = (maxWidth / (104.dp * LocalDensity.current.fontScale)).toInt().coerceIn(1, 5)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            members.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { student ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            MemberAvatar(student, presentation.photo(student), Modifier.size(48.dp))
                            Text(student, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}
