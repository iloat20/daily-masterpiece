package com.dailymasterpiece.app
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.dailymasterpiece.app.ui.nav.AppNav
import org.junit.Rule
import org.junit.Test
class AppNavTest {
    @get:Rule val rule = createComposeRule()
    @Test fun bottomNavShowsFourTabs() {
        rule.setContent { AppNav() }
        rule.onNodeWithText("今日").assertExists()
        rule.onNodeWithText("时间线").assertExists()
        rule.onNodeWithText("探索").assertExists()
        rule.onNodeWithText("设置").assertExists()
    }
    @Test fun navigateToSettings() {
        rule.setContent { AppNav() }
        rule.onNodeWithText("设置").performClick()
        rule.onNodeWithText("每日推送").assertExists()
    }
}