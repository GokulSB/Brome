package com.ripple.chat

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.ripple.chat.data.ThemeMode
import com.ripple.chat.theme.AmoledBackground
import com.ripple.chat.theme.BromeTheme
import com.ripple.chat.theme.PureWhiteBackground
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class BromeUiRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun pureWhiteThemeProvidesPureWhiteBackground() {
        composeRule.setContent {
            BromeTheme(themeMode = ThemeMode.PURE_WHITE) {
                assertEquals(PureWhiteBackground, MaterialTheme.colorScheme.background)
                Text("PureWhiteReady")
            }
        }
        composeRule.onNodeWithText("PureWhiteReady").assertIsDisplayed()
    }

    @Test
    fun amoledThemeProvidesTrueBlackBackground() {
        composeRule.setContent {
            BromeTheme(themeMode = ThemeMode.AMOLED) {
                assertEquals(AmoledBackground, MaterialTheme.colorScheme.background)
                Text("AmoledReady")
            }
        }
        composeRule.onNodeWithText("AmoledReady").assertIsDisplayed()
    }
}
