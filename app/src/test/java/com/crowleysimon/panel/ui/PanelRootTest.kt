package com.crowleysimon.panel.ui

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.R
import com.crowleysimon.panel.key.KeyLearningState
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.settings.ChoiceRow
import com.crowleysimon.panel.settings.JumpRow
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.settings.SettingsSection
import com.crowleysimon.panel.settings.RowAction
import com.crowleysimon.panel.settings.SliderRow
import com.crowleysimon.panel.settings.ToggleRow
import com.crowleysimon.panel.state.PanelPage
import com.crowleysimon.panel.state.PanelUiState
import com.crowleysimon.panel.testing.awaitListFocus
import com.crowleysimon.panel.ui.nav.AppController
import com.crowleysimon.panel.ui.nav.Navigator
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Pins family §1's "hint taps perform exactly the same action as their key" —
 * the silent-contract-violation class that shipped a Weather bug. The hints in
 * the Panel branch (Call / # / ← / →) are tapped here against the real
 * AppController. The pushed-screen hints are E2E-pinned in PanelActivityFlowTest:
 * a JVM unit host cannot compose the Hilt-backed wrappers (HiltTestActivity ships
 * no class in Hilt 2.60.1), so the Panel branch's `#` tap rides the same lambda
 * shape as Call here plus `#`/Close E2E in the flow suite.
 */
@RunWith(RobolectricTestRunner::class)
class PanelRootTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun resetLearning() {
        KeyLearningState.startLearning()
        KeyLearningState.stopLearning()
    }

    private val item = NotificationItem(
        key = "a",
        appName = "TestApp",
        icon = null,
        title = "Alpha",
        body = "body-a",
        postTime = System.currentTimeMillis(),
    )

    private class Recorder {
        var flips = 0
        var accessRequests = 0
        val opened = mutableListOf<String>()
        val dismissed = mutableListOf<String>()
        val undone = mutableListOf<String>()
    }

    private fun root(
        recorder: Recorder = Recorder(),
        navigator: Navigator = Navigator(),
        panel: PanelUiState = PanelUiState(page = PanelPage.NOTIFICATIONS, visible = true),
        pendingKeys: Set<String> = emptySet(),
        sections: List<SettingsSection> = emptyList(),
        notifications: List<NotificationItem> = listOf(item),
        accessGranted: Boolean = true,
        onRowAction: (RowAction) -> Unit = {},
    ): Recorder {
        val controller = AppController(navigator) { recorder.flips++ }
        composeRule.setContent {
            MaterialTheme {
                PanelRoot(
                    navigator = navigator,
                    controller = controller,
                    panel = panel,
                    now = 1_700_000_000_000L,
                    notifications = notifications,
                    snapshotAvailable = true,
                    pendingKeys = pendingKeys,
                    accessGranted = accessGranted,
                    sections = sections,
                    onOpenNotification = { recorder.opened += it.key },
                    onDismissRequest = { recorder.dismissed += it.key },
                    onUndoRequest = { recorder.undone += it.key },
                    onRowAction = onRowAction,
                    onSetupOutcome = {},
                    onJump = {},
                    onRequestNotificationAccess = { recorder.accessRequests++ },
                )
            }
        }
        return recorder
    }

    @Test
    fun callHintFlipsLikeTheHardwareKey() {
        val recorder = root()
        composeRule.onNodeWithText("Call").performClick()
        assertEquals(1, recorder.flips)
    }

    @Test
    fun quickSettingsChangeHintFollowsTheFocusedRowKind() {
        val sections = listOf(
            SettingsSection(
                title = R.string.section_display,
                rows = listOf(
                    SliderRow(RowIds.BRIGHTNESS, R.string.row_brightness, 50, 100),
                    ToggleRow(RowIds.ROTATE, R.string.row_auto_rotate, checked = true),
                    ChoiceRow(
                        RowIds.PROFILE,
                        R.string.row_profile,
                        listOf(R.string.row_profile_ring, R.string.row_profile_vibrate),
                        0,
                    ),
                    JumpRow(RowIds.JUMP_WIFI, R.string.row_jump_wifi),
                ),
            ),
        )
        root(
            panel = PanelUiState(page = PanelPage.QUICK_SETTINGS, visible = true),
            sections = sections,
        )
        composeRule.awaitListFocus("row_${RowIds.BRIGHTNESS}")

        composeRule.onNodeWithText("←→").assertIsDisplayed()
        composeRule.onNodeWithText("Change").assertIsDisplayed()
        composeRule.onNodeWithText("Call").assertIsDisplayed()
        composeRule.onNodeWithText("#").assertIsDisplayed()

        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("row_${RowIds.ROTATE}").assertIsSelected()
        composeRule.onNodeWithText("Change").assertIsDisplayed()

        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("row_${RowIds.PROFILE}").assertIsSelected()
        composeRule.onNodeWithText("Change").assertIsDisplayed()

        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        composeRule.onNodeWithTag("row_${RowIds.JUMP_WIFI}").assertIsSelected()
        composeRule.onNodeWithText("←→").assertDoesNotExist()
        composeRule.onNodeWithText("Change").assertDoesNotExist()
        composeRule.onNodeWithText("Call").assertIsDisplayed()
        composeRule.onNodeWithText("#").assertIsDisplayed()
    }

    @Test
    fun quickSettingsChangeHintPerformsTheSharedRightAction() {
        val actions = mutableListOf<RowAction>()
        val sections = listOf(
            SettingsSection(
                title = R.string.section_display,
                rows = listOf(
                    SliderRow(RowIds.BRIGHTNESS, R.string.row_brightness, 50, 100),
                ),
            ),
        )
        root(
            panel = PanelUiState(page = PanelPage.QUICK_SETTINGS, visible = true),
            sections = sections,
            onRowAction = { actions += it },
        )
        composeRule.awaitListFocus("row_${RowIds.BRIGHTNESS}")

        composeRule.onNodeWithText("←→").performClick()

        assertEquals(listOf(RowAction.Adjust(RowIds.BRIGHTNESS, 1)), actions)
    }

    @Test
    fun notificationsHintsFollowThePopulatedEmptyAndAccessStates() {
        val keyOk = ApplicationProvider.getApplicationContext<Context>().getString(R.string.key_ok)
        val recorder = Recorder()
        val notifications = mutableStateOf(listOf(item))
        val accessGranted = mutableStateOf(true)
        val navigator = Navigator()
        val controller = AppController(navigator) { recorder.flips++ }
        composeRule.setContent {
            MaterialTheme {
                PanelRoot(
                    navigator = navigator,
                    controller = controller,
                    panel = PanelUiState(page = PanelPage.NOTIFICATIONS, visible = true),
                    now = 1_700_000_000_000L,
                    notifications = notifications.value,
                    pendingKeys = emptySet(),
                    accessGranted = accessGranted.value,
                    sections = emptyList(),
                    onOpenNotification = { recorder.opened += it.key },
                    onDismissRequest = { recorder.dismissed += it.key },
                    onUndoRequest = { recorder.undone += it.key },
                    onRowAction = {},
                    onSetupOutcome = {},
                    onJump = {},
                    onRequestNotificationAccess = { recorder.accessRequests++ },
                )
            }
        }

        // Populated: a real row can be opened with OK and dismissed with ←.
        composeRule.onNodeWithText("Open").assertIsDisplayed()
        composeRule.onNodeWithText(keyOk).assertIsDisplayed()
        composeRule.onNodeWithText("Dismiss").assertIsDisplayed()
        composeRule.onNodeWithTag("hint-OK").performClick()
        assertEquals(listOf("a"), recorder.opened)

        // Empty: no row exists, so neither OK Open nor Dismiss is advertised.
        composeRule.runOnIdle { notifications.value = emptyList() }
        composeRule.onNodeWithText("Open").assertDoesNotExist()
        composeRule.onNodeWithText("Dismiss").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-OK").assertDoesNotExist()

        // Access missing: the access row is the only row, and OK grants it.
        composeRule.runOnIdle { accessGranted.value = false }
        composeRule.onNodeWithText("Grant").assertIsDisplayed()
        composeRule.onNodeWithText(keyOk).assertIsDisplayed()
        composeRule.onNodeWithText("Open").assertDoesNotExist()
        composeRule.onNodeWithText("Dismiss").assertDoesNotExist()
        composeRule.onNodeWithTag("hint-OK").performClick()
        assertEquals(1, recorder.accessRequests)
    }

    @Test
    fun dismissHintDismissesTheFocusedNotification() {
        val recorder = root()
        composeRule.onNodeWithText("←").performClick()
        assertEquals(listOf("a"), recorder.dismissed)
    }

    @Test
    fun undoHintUndoesThePendingNotification() {
        val recorder = root(pendingKeys = setOf("a"))
        composeRule.onNodeWithText("→").performClick()
        assertEquals(listOf("a"), recorder.undone)
        // A pending row cannot be opened or dismissed again: Undo replaces both.
        composeRule.onNodeWithText("Open").assertDoesNotExist()
        composeRule.onNodeWithText("Dismiss").assertDoesNotExist()
    }

    @Test
    fun undoHintIsHiddenWithoutPending() {
        root()
        composeRule.onNodeWithText("→").assertDoesNotExist()
    }

    @Test
    fun hintTapsObeyTheLearningGateButStayVisible() {
        KeyLearningState.startLearning()
        val recorder = root()
        composeRule.onNodeWithText("Call").assertExists()   // rendered, per the Task-3 ruling
        composeRule.onNodeWithText("Call").performClick()
        assertEquals(0, recorder.flips)                     // inert while learning
    }
}
