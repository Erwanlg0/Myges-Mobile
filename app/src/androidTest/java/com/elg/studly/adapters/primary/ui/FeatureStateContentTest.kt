package com.elg.studly.adapters.primary.ui

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.elg.studly.R
import com.elg.studly.adapters.primary.state.FeatureUiState
import com.elg.studly.application.usecase.SyncPhase
import com.elg.studly.domain.model.AppError
import com.elg.studly.ui.theme.MygesTheme
import org.junit.Rule
import org.junit.Test

class FeatureStateContentTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun previewKeepsInitialMessageAndCachedContentUsesUpdateMessage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val phase = mutableStateOf(SyncPhase.Initial)
        composeRule.setContent {
            MygesTheme {
                FeatureStateContent(
                    state = FeatureUiState("Ada", loading = false, refreshing = true, syncPhase = phase.value),
                    empty = String::isEmpty,
                    emptyTitle = R.string.grades_empty_title,
                    emptyBody = R.string.grades_empty_body,
                    onRetry = {}
                ) { name -> item { Text(name) } }
            }
        }
        val first = context.getString(R.string.state_loading_first_sync)
        val later = context.getString(R.string.state_loading_update)
        composeRule.onNodeWithText("Ada").assertIsDisplayed()
        composeRule.onNodeWithText(first).assertIsDisplayed()
        composeRule.runOnIdle { phase.value = SyncPhase.Updating }
        composeRule.onNodeWithText(first).assertDoesNotExist()
        composeRule.onNodeWithText(later).assertIsDisplayed()
        composeRule.onNodeWithText("Ada").assertIsDisplayed()
    }

    @Test
    fun emptySectionOnLaterSyncDoesNotShowFirstSyncWarning() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        composeRule.setContent {
            MygesTheme {
                FeatureStateContent(
                    state = FeatureUiState(emptyList<String>(), loading = false, refreshing = true, syncPhase = SyncPhase.Updating),
                    empty = List<String>::isEmpty,
                    emptyTitle = R.string.grades_empty_title,
                    emptyBody = R.string.grades_empty_body,
                    onRetry = {},
                    content = {}
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.state_loading_update)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.state_loading_first_sync)).assertDoesNotExist()
    }

    @Test
    fun loadingStateShowsProgressIndicator() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        composeRule.setContent {
            MygesTheme {
                FeatureStateContent(
                    state = FeatureUiState(emptyList<String>(), loading = true),
                    empty = List<String>::isEmpty,
                    emptyTitle = R.string.grades_empty_title,
                    emptyBody = R.string.grades_empty_body,
                    onRetry = {},
                    content = {}
                )
            }
        }

        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.state_loading)).assertDoesNotExist()
    }

    @Test
    fun cachedContentReplacesTheInitialIndicatorWhileSyncContinues() {
        val state = mutableStateOf(FeatureUiState(emptyList<String>()))
        composeRule.setContent {
            MygesTheme {
                FeatureStateContent(
                    state = state.value,
                    empty = List<String>::isEmpty,
                    emptyTitle = R.string.dashboard_empty_title,
                    emptyBody = R.string.dashboard_empty_body,
                    onRetry = {}
                ) { rows -> item { Text(rows.single()) } }
            }
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        composeRule.onNodeWithText(context.getString(R.string.state_loading)).assertDoesNotExist()
        composeRule.runOnIdle {
            state.value = FeatureUiState(listOf("Ada"), loading = false, refreshing = true, syncPhase = SyncPhase.Updating)
        }
        composeRule.onNodeWithText("Ada").assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.state_loading_update)).assertIsDisplayed()
    }

    @Test
    fun emptyStateShowsLocalizedMessage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        composeRule.setContent {
            MygesTheme {
                FeatureStateContent(
                    state = FeatureUiState(emptyList<String>(), loading = false),
                    empty = List<String>::isEmpty,
                    emptyTitle = R.string.grades_empty_title,
                    emptyBody = R.string.grades_empty_body,
                    onRetry = {},
                    content = {}
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.grades_empty_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.grades_empty_body)).assertIsDisplayed()
    }

    @Test
    fun errorStateShowsLocalizedMessage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        composeRule.setContent {
            MygesTheme {
                FeatureStateContent(
                    state = FeatureUiState(emptyList<String>(), loading = false, error = AppError.Network),
                    empty = List<String>::isEmpty,
                    emptyTitle = R.string.grades_empty_title,
                    emptyBody = R.string.grades_empty_body,
                    onRetry = {},
                    content = {}
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.error_network)).assertIsDisplayed()
    }

    @Test
    fun offlineStateWithoutCacheShowsLocalizedMessage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        composeRule.setContent {
            MygesTheme {
                FeatureStateContent(
                    state = FeatureUiState(emptyList<String>(), loading = false, online = false),
                    empty = List<String>::isEmpty,
                    emptyTitle = R.string.grades_empty_title,
                    emptyBody = R.string.grades_empty_body,
                    onRetry = {},
                    content = {}
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.state_offline_empty_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.state_offline_empty_body)).assertIsDisplayed()
    }
}
