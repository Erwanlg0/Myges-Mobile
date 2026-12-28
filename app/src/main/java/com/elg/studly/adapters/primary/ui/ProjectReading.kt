package com.elg.studly.adapters.primary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.elg.studly.R
import com.elg.studly.domain.model.DisplayOptions
import com.elg.studly.domain.model.ProjectStep

@Composable
internal fun ProjectReader(
    project: AssignmentUi,
    hasFiles: Boolean,
    display: DisplayOptions,
    onDismiss: () -> Unit,
    content: @Composable (ProjectSection) -> Unit
) {
    val title = if (project.session == null) R.string.projects_detail_title else R.string.practicals_detail_title
    DetailDialog(stringResource(title), onDismiss) {
        ProjectSections(project, hasFiles, display, content)
    }
}

@Composable
internal fun DetailDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            val spacious = maxWidth >= 640.dp && maxHeight >= 520.dp
            Surface(
                modifier = Modifier.padding(if (spacious) 24.dp else 0.dp)
                    .widthIn(max = 760.dp).heightIn(max = 920.dp).fillMaxSize(),
                shape = if (spacious) MaterialTheme.shapes.extraLarge else RectangleShape
            ) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            title,
                            Modifier.weight(1f).semantics { heading() },
                            style = MaterialTheme.typography.titleLarge
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.action_close))
                        }
                    }
                    content()
                }
            }
        }
    }
}

@Composable
internal fun ProjectReadingPane(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

internal fun ProjectStep.instructionLines() =
    title.lineSequence().map(String::trimEnd).filter(String::isNotBlank).toList()
