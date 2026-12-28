package com.elg.studly.adapters.primary.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.elg.studly.R
import com.elg.studly.adapters.primary.state.FeatureUiState
import com.elg.studly.adapters.primary.viewmodel.StudentViewModel
import com.elg.studly.domain.model.DirectoryPerson
import com.elg.studly.domain.model.DirectoryRole
import com.elg.studly.domain.model.SyncFeature

@Composable
fun DirectoryScreen(viewModel: StudentViewModel) {
    val state by viewModel.directory.collectAsStateWithLifecycle()
    DirectoryContent(state) { viewModel.refresh(SyncFeature.Directory) }
}

@Composable
internal fun DirectoryContent(state: FeatureUiState<List<DirectoryPerson>>, onRetry: () -> Unit) {
    val people = state.data
    val years = remember(people) { people.mapNotNull { it.year }.distinct().sortedDescending() }
    var year by rememberSaveable(years) { mutableStateOf(years.firstOrNull()) }
    var role by rememberSaveable { mutableStateOf<DirectoryRole?>(null) }
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    var search by rememberSaveable { mutableStateOf("") }
    val candidates = remember(people, year, role) {
        people.filter { (year == null || it.year == year) && (role == null || it.role == role) }
            .sortedBy { it.displayName.lowercase() }
    }
    val groups = remember(candidates) {
        candidates.mapNotNull { it.groupName?.takeIf(String::isNotBlank) }.distinct().sorted()
    }
    val activeGroup = group?.takeIf { it in groups }
    val index = remember(candidates) {
        candidates.associate { it.id to listOfNotNull(it.displayName, it.email, it.groupName)
            .joinToString(" ").searchTerms().joinToString(" ") }
    }
    val matches = remember(index, candidates, search, activeGroup) {
        val words = search.searchTerms()
        candidates.filter { person ->
            (activeGroup == null || person.groupName == activeGroup) && words.all { it in index.getValue(person.id) }
        }
    }
    FeatureStateContent(
        state = state, empty = List<DirectoryPerson>::isEmpty,
        emptyTitle = R.string.directory_empty_title, emptyBody = R.string.directory_empty_body,
        onRetry = onRetry
    ) {
        item {
            DirectorySearch(search) { search = it }
        }
        item {
            val roles = mapOf(
                R.string.directory_all_roles to null,
                R.string.directory_students to DirectoryRole.Student,
                R.string.directory_teachers to DirectoryRole.Teacher
            )
            StudySections(roles.keys.toList(), roles.entries.first { it.value == role }.key) {
                role = roles[it]
                group = null
            }
        }
        if (years.isNotEmpty() || groups.isNotEmpty()) item {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    maxItemsInEachRow = if (maxWidth < 300.dp * LocalDensity.current.fontScale) 1 else 2,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (years.isNotEmpty()) CourseFilter(
                        Modifier.weight(1f), listOf(null) + years, year ?: stringResource(R.string.common_all),
                        caption = R.string.profile_year
                    ) {
                        year = it
                        group = null
                    }
                    if (groups.isNotEmpty()) CourseFilter(
                        Modifier.weight(1.3f), listOf(null) + groups,
                        activeGroup ?: stringResource(R.string.directory_all_groups),
                        caption = R.string.directory_class, allLabel = R.string.directory_all_groups
                    ) { group = it }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (matches.isEmpty()) stringResource(R.string.directory_empty_title)
                    else stringResource(R.string.directory_count, matches.size),
                    Modifier.weight(1f), style = MaterialTheme.typography.titleSmall
                )
                if (search.isNotEmpty() || activeGroup != null || role != null || year != years.firstOrNull() || matches.isEmpty()) {
                    TextButton(onClick = {
                        search = ""
                        role = null
                        group = null
                        year = years.firstOrNull()
                    }) { Text(stringResource(R.string.directory_reset)) }
                }
            }
        }
        items(matches, key = { it.id }) { person -> DirectoryPersonCard(person) }
    }
}

@Composable
private fun DirectorySearch(search: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = search, onValueChange = onChange, singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("directory-search"),
        shape = MaterialTheme.shapes.large,
        placeholder = { Text(stringResource(R.string.directory_search)) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = {
            if (search.isNotEmpty()) IconButton(onClick = { onChange("") }) {
                Icon(Icons.Rounded.Close, stringResource(R.string.directory_clear))
            }
        }
    )
}

@Composable
private fun DirectoryPersonCard(person: DirectoryPerson) {
    val role = if (person.role == DirectoryRole.Teacher) R.string.directory_teacher else R.string.directory_student
    CardSurface {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MemberAvatar(person.displayName, person.avatarUrl, Modifier.size(52.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(person.displayName.orUntitled(), style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(stringResource(role), person.groupName, person.year).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary
                )
                person.email?.takeIf(String::isNotBlank)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
