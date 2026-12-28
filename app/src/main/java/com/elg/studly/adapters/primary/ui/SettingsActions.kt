package com.elg.studly.adapters.primary.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.elg.studly.BuildConfig
import com.elg.studly.R

private const val SOURCE_CODE_URL = "https://github.com/Erwanlg0/Myges-Mobile"
private const val PRIVACY_POLICY_URL = "$SOURCE_CODE_URL/blob/main/PRIVACY.MD"
private const val LICENSES_URL = "$SOURCE_CODE_URL/blob/main/THIRD_PARTY_LICENSES.md"
private const val GITHUB_ISSUES_BUG_URL = "$SOURCE_CODE_URL/issues/new?labels=bug"
private const val GITHUB_ISSUES_FEATURE_URL = "$SOURCE_CODE_URL/issues/new?labels=enhancement"

internal fun LazyListScope.aboutPreferences() {
    item {
        SettingsCard {
            PreferenceTitle(R.string.app_name)
            Text(
                stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                stringResource(R.string.about_unofficial_disclaimer),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    item {
        SettingsCard {
            val context = LocalContext.current
            SettingsAction(R.string.about_privacy_policy, Icons.Rounded.Shield) { context.openLink(PRIVACY_POLICY_URL) }
            SettingsAction(R.string.about_licenses, Icons.Rounded.Description) { context.openLink(LICENSES_URL) }
            SettingsAction(R.string.about_source_code, Icons.Rounded.Code) { context.openLink(SOURCE_CODE_URL) }
        }
    }
    item {
        SettingsCard {
            val context = LocalContext.current
            PreferenceTitle(R.string.settings_feedback)
            SettingsAction(R.string.settings_rate_play_store, Icons.Rounded.Star) {
                val market = Intent(Intent.ACTION_VIEW, "market://details?id=${context.packageName}".toUri())
                    .setPackage("com.android.vending")
                try {
                    context.startActivity(market)
                } catch (_: ActivityNotFoundException) {
                    context.openLink("https://play.google.com/store/apps/details?id=${context.packageName}")
                }
            }
            SettingsAction(R.string.about_report_bug, Icons.Rounded.BugReport) { context.openLink(GITHUB_ISSUES_BUG_URL) }
            SettingsAction(R.string.about_suggest_improvement, Icons.Rounded.Lightbulb) {
                context.openLink(GITHUB_ISSUES_FEATURE_URL)
            }
        }
    }
}

private fun Context.openLink(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.settings_link_error, Toast.LENGTH_SHORT).show()
    }
}

@Composable
internal fun SessionActions(onClearCache: () -> Unit, onLogout: () -> Unit) {
    SettingsAction(R.string.settings_clear_cache, Icons.Rounded.Delete, external = false, onClick = onClearCache)
    SettingsAction(R.string.settings_logout, Icons.AutoMirrored.Rounded.Logout, external = false, onClick = onLogout)
}

@Composable
private fun SettingsAction(@StringRes title: Int, icon: ImageVector, external: Boolean = true, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val tint = if (external) colors.primary else colors.error
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tint)
        Text(
            stringResource(title), Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = if (external) colors.onSurface else tint
        )
        if (external) Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
    }
}
