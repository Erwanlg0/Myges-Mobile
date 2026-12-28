package com.elg.studly.adapters.primary.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.elg.studly.R
import com.elg.studly.domain.model.ProjectStep
import com.elg.studly.ui.theme.MygesTheme
import org.junit.Rule
import org.junit.Test

class AdaptiveContentTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun longInstructionsWrapAndLastParagraphIsReachable() {
        val instructions = "Livrables\n" + "Une très longue consigne ".repeat(80) + "\n\nDernier livrable"
        compose.setContent {
            MygesTheme {
                Box(Modifier.width(280.dp)) {
                    ProjectReadingPane {
                        ProjectSteps(listOf(ProjectStep("1", instructions, null, null)), largeText = true)
                    }
                }
            }
        }
        compose.onNodeWithText("Dernier livrable").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun compactSettingsOpenAndCloseCategory() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            MygesTheme {
                Box(Modifier.width(300.dp)) {
                    SettingsLayout { category, _ -> item { Text("Panel ${category.name}") } }
                }
            }
        }
        val appearance = context.getString(R.string.settings_appearance)
        compose.onNodeWithText(appearance).performClick()
        compose.onNodeWithText("Panel Appearance").assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.settings_categories)).performClick()
        compose.onNodeWithText(appearance).assertIsDisplayed()
    }
}
