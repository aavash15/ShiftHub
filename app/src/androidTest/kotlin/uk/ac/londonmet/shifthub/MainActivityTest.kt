package uk.ac.londonmet.shifthub

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class MainActivityTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun loginScreen_rendersPortalAndQuickDemoChips() {
        composeRule.onNodeWithText("SHIFTHUB").assertIsDisplayed()
        composeRule.onNodeWithText("Alex (Mgr)").assertIsDisplayed()
        composeRule.onNodeWithText("Sam (20h)").assertIsDisplayed()
        composeRule.onNodeWithText("Bhabuk").assertIsDisplayed()
        composeRule.onNodeWithText("Alex (Mgr)").performClick()
        composeRule.onNodeWithText("manager@example.test").assertIsDisplayed()
    }
}
