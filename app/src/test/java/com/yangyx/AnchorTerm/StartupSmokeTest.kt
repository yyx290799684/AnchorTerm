package com.yangyx.AnchorTerm

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.yangyx.AnchorTerm.model.AppLanguage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 33, 35, 36], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class StartupSmokeTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainActivityLaunchesInChineseAndNavigatesAllTabs() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_terminal").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_files").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_keys").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("accounts_add_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("account_label_input").assertExists()
        composeTestRule.onNodeWithTag("account_cancel_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("vault_tab_ssh").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_settings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lang_chip_chinese").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lang_chip_english").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("lang_chip_chinese").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_sessions").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sessions_manage_groups_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("groups_add_button").assertExists()
        composeTestRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sessions_fab_new").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("session_group_dropdown").assertExists()
    }
}
