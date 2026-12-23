package mano.algo.caster

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CasterUiSmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun bottomNavigationTabs_areDisplayedAndClickable() {
        composeRule.onNodeWithText("Share").assertIsDisplayed()
        composeRule.onNodeWithText("Remote").assertIsDisplayed()
        composeRule.onNodeWithText("Connect").assertIsDisplayed()
        composeRule.onNodeWithText("Tools").assertIsDisplayed()

        composeRule.onNodeWithText("Tools").performClick()
        composeRule.onNodeWithText("Scenes & Wake-on-LAN").assertIsDisplayed()
    }
}
