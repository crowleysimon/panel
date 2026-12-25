package com.crowleysimon.panel.ui

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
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
import com.crowleysimon.panel.testing.robots.ScreenTestHarness
import com.crowleysimon.panel.testing.robots.screen.PanelRootRobot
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
    val harness = ScreenTestHarness()
    private val panelRoot = PanelRootRobot(harness)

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
        panelRoot.show(
            navigator = navigator,
            onFlip = { recorder.flips++ },
            panel = panel,
            notifications = notifications,
            pendingKeys = pendingKeys,
            accessGranted = accessGranted,
            sections = sections,
            onOpen = { recorder.opened += it.key },
            onDismiss = { recorder.dismissed += it.key },
            onUndo = { recorder.undone += it.key },
            onRowAction = onRowAction,
            onGrant = { recorder.accessRequests++ },
        )
        return recorder
    }

    @Test
    fun callHintFlipsLikeTheHardwareKey() {
        val recorder = root()
        panelRoot.clickText("Call")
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
        panelRoot.awaitListFocused("row_${RowIds.BRIGHTNESS}")
        panelRoot.assertTextDisplayed("←→")
        panelRoot.assertTextDisplayed("Change")
        panelRoot.assertTextDisplayed("Call")
        panelRoot.assertTextDisplayed("#")

        panelRoot.pressedKey(Key.DirectionDown)
        panelRoot.assertTagSelected("row_${RowIds.ROTATE}")
        panelRoot.assertTextDisplayed("Change")

        panelRoot.pressedKey(Key.DirectionDown)
        panelRoot.assertTagSelected("row_${RowIds.PROFILE}")
        panelRoot.assertTextDisplayed("Change")

        panelRoot.pressedKey(Key.DirectionDown)
        panelRoot.assertTagSelected("row_${RowIds.JUMP_WIFI}")
        panelRoot.assertTextAbsent("←→")
        panelRoot.assertTextAbsent("Change")
        panelRoot.assertTextDisplayed("Call")
        panelRoot.assertTextDisplayed("#")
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
        panelRoot.awaitListFocused("row_${RowIds.BRIGHTNESS}")
        panelRoot.clickText("←→")
        assertEquals(listOf(RowAction.Adjust(RowIds.BRIGHTNESS, 1)), actions)
    }

    @Test
    fun notificationsHintsFollowThePopulatedEmptyAndAccessStates() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<Context>()
        val keyOk = context.getString(R.string.key_ok)
        val recorder = Recorder()
        val notifications = mutableStateOf(listOf(item))
        val accessGranted = mutableStateOf(true)
        val navigator = Navigator()
        panelRoot.showChangingAccess(
            navigator = navigator,
            onFlip = { recorder.flips++ },
            notifications = notifications,
            accessGranted = accessGranted,
            onOpen = { recorder.opened += it.key },
            onDismiss = { recorder.dismissed += it.key },
            onUndo = { recorder.undone += it.key },
            onGrant = { recorder.accessRequests++ },
        )

        // Populated: a real row can be opened with OK and dismissed with ←.
        panelRoot.assertTextDisplayed("Open")
        panelRoot.assertTextDisplayed(keyOk)
        panelRoot.assertTextDisplayed("Dismiss")
        panelRoot.clickTag("hint-OK")
        assertEquals(listOf("a"), recorder.opened)

        // Empty: no row exists, so neither OK Open nor Dismiss is advertised.
        panelRoot.runOnIdle { notifications.value = emptyList() }
        panelRoot.assertTextAbsent("Open")
        panelRoot.assertTextAbsent("Dismiss")
        panelRoot.assertTagAbsent("hint-OK")

        // Access missing: the access row is the only row, and OK grants it.
        panelRoot.runOnIdle { accessGranted.value = false }
        panelRoot.assertTextDisplayed("Grant")
        panelRoot.assertTextDisplayed(keyOk)
        panelRoot.assertTextAbsent("Open")
        panelRoot.assertTextAbsent("Dismiss")
        panelRoot.clickTag("hint-OK")
        assertEquals(1, recorder.accessRequests)
    }

    @Test
    fun dismissHintDismissesTheFocusedNotification() {
        val recorder = root()
        panelRoot.clickText("←")
        assertEquals(listOf("a"), recorder.dismissed)
    }

    @Test
    fun undoHintUndoesThePendingNotification() {
        val recorder = root(pendingKeys = setOf("a"))
        panelRoot.clickText("→")
        assertEquals(listOf("a"), recorder.undone)
        // A pending row cannot be opened or dismissed again: Undo replaces both.
        panelRoot.assertTextAbsent("Open")
        panelRoot.assertTextAbsent("Dismiss")
    }

    @Test
    fun undoHintIsHiddenWithoutPending() {
        root()
        panelRoot.assertTextAbsent("→")
    }

    @Test
    fun hintTapsObeyTheLearningGateButStayVisible() {
        KeyLearningState.startLearning()
        val recorder = root()
        panelRoot.assertTextExists("Call")   // rendered, per the Task-3 ruling
        panelRoot.clickText("Call")
        assertEquals(0, recorder.flips)             // inert while learning
    }
}
