package com.elg.studly.adapters.primary.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.elg.studly.R
import com.elg.studly.domain.model.UserSettings

internal enum class SettingsCategory(
    @get:StringRes val title: Int,
    @get:StringRes val subtitle: Int,
    val icon: ImageVector,
    val sections: List<Int> = emptyList()
) {
    Appearance(R.string.settings_appearance, R.string.settings_appearance_hint, Icons.Rounded.Palette),
    Studies(
        R.string.settings_studies, R.string.settings_studies_hint, Icons.Rounded.School,
        listOf(R.string.agenda_title, R.string.grades_title, R.string.projects_title)
    ),
    Alerts(
        R.string.settings_alerts, R.string.settings_alerts_hint, Icons.Rounded.Notifications,
        listOf(R.string.settings_updates_tab, R.string.settings_reminders_tab)
    ),
    Sync(
        R.string.settings_data, R.string.settings_data_hint, Icons.Rounded.Sync,
        listOf(R.string.settings_calendar, R.string.settings_refresh)
    ),
    Account(R.string.settings_session, R.string.settings_session_hint, Icons.Rounded.AccountCircle),
    About(R.string.settings_about, R.string.settings_about_hint, Icons.Rounded.Info)
}

@Composable
internal fun SettingsLayout(
    settings: UserSettings? = null,
    initialCategory: SettingsCategory? = null,
    content: LazyListScope.(SettingsCategory, Int?) -> Unit
) {
    var selection by rememberSaveable { mutableStateOf(initialCategory) }
    val listState = rememberLazyListState()
    BoxWithConstraints(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        val split = maxWidth >= 740.dp && LocalDensity.current.fontScale < 1.5f
        val current = selection ?: SettingsCategory.Appearance.takeIf { split }
        BackHandler(!split && current != null) { selection = null }
        Row(Modifier.widthIn(max = if (split) 1080.dp else 640.dp).fillMaxSize()) {
            if (split || current == null) {
                LazyColumn(
                    modifier = if (split) Modifier.width(320.dp) else Modifier.fillMaxWidth(),
                    state = listState,
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    item {
                        AppearanceBanner(settings, current == SettingsCategory.Appearance) {
                            selection = SettingsCategory.Appearance
                        }
                    }
                    item {
                        CategoryGroup(R.string.settings_personal, current, { selection = it }, SettingsCategory.Studies)
                    }
                    item {
                        CategoryGroup(
                            R.string.settings_services, current, { selection = it },
                            SettingsCategory.Alerts, SettingsCategory.Sync
                        )
                    }
                    item {
                        CategoryGroup(
                            R.string.settings_account, current, { selection = it },
                            SettingsCategory.Account, SettingsCategory.About
                        )
                    }
                }
            }
            if (current != null) key(current) {
                var section by rememberSaveable { mutableStateOf(current.sections.firstOrNull()) }
                Column(Modifier.weight(1f)) {
                    DetailHeader(current, split) { selection = null }
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        section?.let { active ->
                            item {
                                StudySections(current.sections, active) { section = it }
                            }
                        }
                        content(current, section)
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryGroup(
    @StringRes title: Int,
    current: SettingsCategory?,
    onSelect: (SettingsCategory) -> Unit,
    vararg categories: SettingsCategory
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            stringResource(title),
            Modifier.padding(start = 6.dp).semantics { heading() },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        CardSurface {
            Column {
                categories.forEachIndexed { index, category ->
                    if (index > 0) HorizontalDivider(
                        Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                    CategoryRow(category, current == category) { onSelect(category) }
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(category: SettingsCategory, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = when (category) {
        SettingsCategory.Alerts -> colors.tertiary
        SettingsCategory.Sync -> colors.secondary
        SettingsCategory.About -> colors.onSurfaceVariant
        else -> colors.primary
    }
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) colors.primary.copy(alpha = 0.13f) else Color.Transparent)
            .selectable(selected, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (LocalDensity.current.fontScale < 1.4f) {
            Box(
                Modifier.size(40.dp).background(tint.copy(alpha = 0.1f), MaterialTheme.shapes.medium),
                contentAlignment = Alignment.Center
            ) { Icon(category.icon, null, tint = tint) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(category.title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(category.subtitle), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
    }
}

@Composable
private fun DetailHeader(category: SettingsCategory, split: Boolean, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (split) {
            Icon(category.icon, null, tint = MaterialTheme.colorScheme.primary)
        } else {
            IconButton(onClick = onBack, modifier = Modifier.background(MaterialTheme.colorScheme.surface, CircleShape)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.settings_categories))
            }
        }
        Text(
            stringResource(category.title),
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
internal fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    CardSurface {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}
