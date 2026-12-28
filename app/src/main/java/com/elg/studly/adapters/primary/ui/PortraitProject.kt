package com.elg.studly.adapters.primary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.elg.studly.R
import com.elg.studly.domain.model.DisplayOptions
import com.elg.studly.domain.model.ProjectGroup
import com.elg.studly.domain.model.ProjectStep
import java.time.Instant

internal enum class ProjectSection(val title: Int) {
    Instructions(R.string.project_instructions),
    Details(R.string.project_info_tab),
    Team(R.string.project_team_tab),
    Files(R.string.project_files_tab),
    Submissions(R.string.project_submissions_tab)
}

@Composable
internal fun ProjectSections(
    project: AssignmentUi,
    hasFiles: Boolean,
    display: DisplayOptions,
    content: @Composable (ProjectSection) -> Unit
) {
    val sections = buildList {
        if (project.steps.isNotEmpty()) add(ProjectSection.Instructions)
        add(ProjectSection.Details)
        if (project.groups.isNotEmpty()) add(ProjectSection.Team)
        if (hasFiles) add(ProjectSection.Files)
        if (project.groups.any { it.isMine }) add(ProjectSection.Submissions)
    }
    var selected by rememberSaveable(project.id) {
        mutableStateOf(if (display.openTeamFirst && ProjectSection.Team in sections) ProjectSection.Team else sections.first())
    }
    val current = selected.takeIf { it in sections } ?: ProjectSection.Details
    val index = sections.indexOf(current)
    val buttons: @Composable () -> Unit = {
        sections.forEach { section ->
            Tab(
                selected = current == section,
                onClick = { selected = section },
                text = { Text(stringResource(section.title)) }
            )
        }
    }
    when (sections.size) {
        1 -> HorizontalDivider()
        2 -> PrimaryTabRow(selectedTabIndex = index, tabs = buttons)
        else -> PrimaryScrollableTabRow(
            selectedTabIndex = index,
            edgePadding = 4.dp,
            minTabWidth = 72.dp,
            tabs = buttons
        )
    }
    val tabs = rememberSaveableStateHolder()
    tabs.SaveableStateProvider(current.name) {
        ProjectReadingPane {
            ProjectIntro(project)
            if (current == ProjectSection.Instructions) {
                ProjectSteps(project.steps, display.largeProjectText, project.deadline)
            } else {
                content(current)
            }
        }
    }
}

@Composable
internal fun ProjectMembers(
    group: ProjectGroup,
    presentation: GroupPresentation,
    onChat: (() -> Unit)?
) {
    DataCard {
        Text(stringResource(R.string.projects_my_group, group.name), style = MaterialTheme.typography.titleMedium)
        GroupSize(group, presentation)
        if (group.students.isEmpty()) {
            Text(stringResource(R.string.projects_group_empty))
        }
        presentation.members(group).forEach { student ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MemberAvatar(student, presentation.photo(student), Modifier.size(40.dp))
                Text(student, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (onChat != null) Button(onClick = onChat, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Forum, null, Modifier.padding(end = 8.dp))
            Text(stringResource(R.string.projects_chat_open))
        }
    }
}

@Composable
internal fun MemberAvatar(student: String, photo: String?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.background(colors.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        val url = remember(photo) { photo.directoryImageUrl() }
        var loaded by remember(url) { mutableStateOf(false) }
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = if (loaded) stringResource(R.string.profile_avatar_cd, student) else null,
                modifier = Modifier.matchParentSize().clip(CircleShape),
                contentScale = ContentScale.Crop,
                onSuccess = { loaded = true },
                onError = { loaded = false }
            )
        }
        if (!loaded) {
            Text(
                student.trim().take(1).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onPrimaryContainer
            )
        }
    }
}

@Composable
internal fun ProjectIntro(project: AssignmentUi) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                project.name.orUntitled(),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            project.courseName?.takeIf(String::isNotBlank)?.let {
                Text(it, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            ProjectDeadline(project.deadline)
            if (project.steps.isNotEmpty()) ProjectProgress(project)
        }
    }
}

@Composable
internal fun ProjectDeadline(deadline: Instant?) {
    if (deadline == null) return
    val accent = MaterialTheme.colorScheme.primary
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Rounded.Schedule, stringResource(R.string.projects_deadline), Modifier.size(18.dp), tint = accent)
        Text(formatInstant(deadline), color = accent, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
internal fun ProjectProgress(project: AssignmentUi) {
    val progress = project.progress
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            if (progress.totalSteps == 0) stringResource(R.string.projects_no_steps)
            else stringResource(R.string.projects_steps_completed, progress.completedSteps, progress.totalSteps),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurfaceVariant
        )
        LinearProgressIndicator(
            progress = { progress.fraction.toFloat() },
            modifier = Modifier.fillMaxWidth(),
            trackColor = colors.primary.copy(alpha = 0.14f)
        )
    }
}

@Composable
internal fun ProjectSteps(steps: List<ProjectStep>, largeText: Boolean, deadline: Instant? = null) {
    steps.forEachIndexed { index, step ->
        if (index > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
        InstructionStep(step, index + 1, step.deadline != deadline, largeText)
    }
}

@Composable
private fun InstructionStep(step: ProjectStep, number: Int, showDate: Boolean, largeText: Boolean) {
    val lines = remember(step.title) { step.instructionLines() }
    val title = lines.firstOrNull()?.takeIf { it.length <= 80 }
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.sizeIn(minWidth = 36.dp, minHeight = 36.dp).background(colors.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(number.toString(), color = colors.onPrimaryContainer, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                title ?: stringResource(R.string.projects_steps_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            val meta = listOfNotNull(step.status, formatInstant(step.deadline).takeIf { showDate })
                .filter(String::isNotBlank).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
    val body = if (title == null) lines else lines.drop(1)
    if (body.isEmpty()) return
    val style = MaterialTheme.typography.bodyLarge
    val readingStyle = if (largeText) style.copy(fontSize = 20.sp, lineHeight = 30.sp) else style
    SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            body.forEach { line ->
                val indent = if (listPrefix.containsMatchIn(line)) TextIndent(restLine = 24.sp) else null
                Text(line, style = readingStyle.copy(textIndent = indent))
            }
        }
    }
}

private val listPrefix = Regex("""^\s*(?:\d+[./)]|[-•])\s""")
