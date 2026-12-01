package com.connect.chat.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** UI tests for [com.connect.chat.ui.main.MainScreen]. */
class MainScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Before
  fun setup() {
    composeTestRule.setContent { MainScreen(onNavigate = {}) }
  }

  @Test
  fun appTitle_and_tabs_exist() {
    composeTestRule.onNodeWithText("Connect").assertExists()
    composeTestRule.onNodeWithText("Chats").assertExists()
    composeTestRule.onNodeWithText("Status").assertExists()
    composeTestRule.onNodeWithText("Calls").assertExists()
    composeTestRule.onNodeWithText("Vault").assertExists()
    composeTestRule.onNodeWithText("Settings").assertExists()
  }
}
