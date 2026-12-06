package com.yunai.phototube

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.assertEquals
import org.junit.Test

/** Verifies Settings sub-route dismissal and recreation preserve scroll position (synthetic fixture only). */
class SettingsVideoReturnTest : RemoteAppTest() {
    private fun openSettingsAtAppearance() {
        rule.onNodeWithContentDescription("相册标签").performClick()
        rule.onNodeWithContentDescription("设置").performClick()
        rule.onNodeWithText("外观").performScrollTo().assertIsDisplayed()
    }

    @Test fun closeAndSystemBackReturnToTheSameSettingsPosition() {
        openSettingsAtAppearance()
        val before = rule.onNodeWithText("外观").fetchSemanticsNode().boundsInWindow
        for (systemBack in listOf(false, true)) {
            rule.onNodeWithText("外观").performClick()
            rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("返回设置").fetchSemanticsNodes().isNotEmpty() }
            if (systemBack) UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
            else rule.onNodeWithContentDescription("返回设置").performClick()
            rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("返回设置").fetchSemanticsNodes().isEmpty() }
            rule.onNodeWithTag("settings-screen").assertIsDisplayed()
            rule.onNodeWithContentDescription("返回相册").assertIsDisplayed()
            assertEquals(before, rule.onNodeWithText("外观").fetchSemanticsNode().boundsInWindow)
        }
    }

    @Test fun recreationKeepsAppearanceAndItsSettingsDestination() {
        openSettingsAtAppearance()
        val before = rule.onNodeWithText("外观").fetchSemanticsNode().boundsInWindow
        rule.onNodeWithText("外观").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("返回设置").fetchSemanticsNodes().isNotEmpty() }
        rule.activityRule.scenario.recreate()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("返回设置").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("返回设置").performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("返回设置").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithTag("settings-screen").assertIsDisplayed()
        rule.onNodeWithText("外观").assertIsDisplayed()
        assertEquals(before, rule.onNodeWithText("外观").fetchSemanticsNode().boundsInWindow)
    }
}
