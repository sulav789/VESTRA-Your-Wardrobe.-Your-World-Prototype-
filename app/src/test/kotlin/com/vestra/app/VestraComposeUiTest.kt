package com.vestra.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VestraComposeUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `onboarding skip enters 5-tab main shell and navigates to Profile`() {
        composeRule.waitUntilExactlyOneExists(
            hasText("Your personal wardrobe, digitally recreated."),
            timeoutMillis = 5_000
        )
        composeRule.onNodeWithText("SKIP").performClick()

        composeRule.waitUntilExactlyOneExists(hasText("Home"), timeoutMillis = 5_000)
        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.onNodeWithText("My Wardrobe").assertIsDisplayed()
        composeRule.onNodeWithText("Outfit Studio").assertIsDisplayed()
        composeRule.onNodeWithText("Saved Outfits").assertIsDisplayed()
        composeRule.onNodeWithText("Profile").assertIsDisplayed()

        composeRule.onNodeWithText("Profile").performClick()
        composeRule.waitUntilExactlyOneExists(hasText("Personal Body Profile"), timeoutMillis = 5_000)
        composeRule.onNodeWithText("Personal Body Profile").assertIsDisplayed()
    }
}
