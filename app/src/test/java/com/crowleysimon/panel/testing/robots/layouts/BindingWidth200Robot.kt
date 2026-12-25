package com.crowleysimon.panel.testing.robots.layouts

import android.content.Context
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.panel.notifications.NotificationItem
import com.crowleysimon.panel.notifications.NotificationRepository
import com.crowleysimon.panel.settings.RowIds
import com.crowleysimon.panel.testing.robots.PanelActivityRobot
import com.crowleysimon.panel.testing.robots.ScreenRobot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/** A row a binding-width walk asserts on: numbered label, live value, options. */
data class BindingWidthRow(
    val id: String,
    val label: String,
    val value: String? = null,
    val options: List<String> = emptyList(),
)

class BindingWidth200Robot(harness: PanelActivityRobot) : ScreenRobot<PanelActivityRobot>(harness) {
    private fun context(): Context = ApplicationProvider.getApplicationContext()

    fun leaveSetup(notificationsTitle: String) {
        driver.hardwareKey(KeyEvent.KEYCODE_BACK)
        driver.withCompose {
            onAllNodesWithText(notificationsTitle).onFirst().assertIsDisplayed()
        }
    }

    fun openQuickSettings() {
        driver.hardwareKey(KeyEvent.KEYCODE_CALL)
        driver.awaitListFocus("row_${RowIds.BRIGHTNESS}")
    }

    fun openSettings() {
        driver.hardwareKey(KeyEvent.KEYCODE_POUND)
        driver.awaitListFocus("row_${RowIds.THEME}")
    }

    fun moveDown() {
        driver.hardwareKey(KeyEvent.KEYCODE_DPAD_DOWN)
    }

    /**
     * Walks the D-pad list from its first row, one real Down per step, asserting
     * on the way that the focused row's numbered label, its live value and its
     * option pills all render on one line. The value and options live on the
     * focused row, so they are composed whenever the assertion runs.
     */
    fun walkAssertingEachRowRenders(rows: List<BindingWidthRow>) {
        rows.forEachIndexed { index, row ->
            assertTagSelected("row_${row.id}")
            assertRendersOnOneLine(row.label)
            row.value?.let { assertRendersOnOneLine(it) }
            row.options.forEach { assertRendersOnOneLine(it) }
            if (index < rows.lastIndex) {
                moveDown()
            }
        }
    }

    /** Displayed, on exactly one line, not ellipsized or clipped — the 200 dp render contract. */
    fun assertRendersOnOneLine(text: String) {
        driver.withCompose {
            val node = onNodeWithText(text, useUnmergedTree = true)
            node.assertIsDisplayed()
            val nodeWidth = node.fetchSemanticsNode().size.width
            val layout = node.textLayoutResult()
            assertEquals("'$text' wrapped to ${layout.lineCount} lines at 200dp", 1, layout.lineCount)
            assertFalse("'$text' was ellipsized at 200dp", layout.isLineEllipsized(0))
            // The drawn line must fit the node that holds it. `TextLayoutResult.size`
            // can be wider than the node (an autoSize layout under Clip lays the text
            // out at its intrinsic width and lets the node clip it), so the node's
            // own width is the boundary the line may not cross.
            val lineRight = layout.getLineRight(0)
            assertTrue(
                "'$text' draws to x=$lineRight beyond its ${nodeWidth}px node at 200dp",
                lineRight <= nodeWidth + 1f,
            )
        }
    }

    private fun SemanticsNodeInteraction.textLayoutResult(): TextLayoutResult {
        var layout: TextLayoutResult? = null
        performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
            val results = mutableListOf<TextLayoutResult>()
            action(results)
            layout = results.singleOrNull()
        }
        return checkNotNull(layout) { "the node has no text layout result" }
    }

    /** The bar's last hint must sit within its own padding of the root bottom. */
    fun assertHintBarPinned(lastHintText: String) {
        driver.withCompose {
            val rootBottom = onRoot().fetchSemanticsNode().boundsInRoot.bottom
            val hintBottom = onNodeWithText(lastHintText).fetchSemanticsNode().boundsInRoot.bottom
            val gap = rootBottom - hintBottom
            assertTrue("the hint bar must stay pinned (gap was $gap)", gap in 0f..MAX_HINT_GAP_PX)
        }
    }

    /**
     * AnimatedContent measures its incoming screen across the slide/size
     * transition; advance the clock to the end and wait for the page that is
     * leaving to drop out of the semantics tree before the pushed screen's
     * geometry is measured.
     */
    fun settleTransition(leavingTitle: String) {
        driver.withCompose { mainClock.advanceTimeBy(2_000) }
        waitForIdle()
        waitUntil(5_000) {
            driver.withCompose {
                onAllNodesWithText(leavingTitle).fetchSemanticsNodes().isEmpty()
            }
        }
    }

    fun grantListenerAccess(interceptorClass: String) {
        Settings.Secure.putString(
            context().contentResolver,
            "enabled_notification_listeners",
            "${context().packageName}/$interceptorClass",
        )
        driver.moveActivityTo(Lifecycle.State.CREATED)
        driver.moveActivityTo(Lifecycle.State.RESUMED)
        waitForIdle()
    }

    fun seed(repository: NotificationRepository, vararg items: NotificationItem) {
        repository.replaceAll(items.toList())
        waitForIdle()
    }

    fun awaitNotificationFocus(key: String) {
        driver.awaitListFocus("notif_$key")
    }

    fun assertNotificationSelected(key: String) = assertTagSelected("notif_$key")

    fun assertNotificationHintsDisplayed(vararg hints: String) {
        hints.forEach { assertTextDisplayed(it) }
    }

    fun assertUndoHintAbsent(undoHint: String) = assertTextAbsent(undoHint)

    fun assertChoicePillsKeepDesignedPadding(systemText: String, lightText: String) {
        driver.withCompose {
            val system = onNodeWithText(systemText, useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            val light = onNodeWithText(lightText, useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
            val gap = (light.left - system.right).value

            assertTrue(
                "option pills kept only ${gap}dp between labels at 360dp; " +
                    "the kit's 12dp padding gives 32dp and the binding-width " +
                    "tightening gives 24dp",
                gap >= 30f,
            )
        }
    }

    private companion object {
        /** One bar padding plus a stacked hint row, in px at the test density (200 dp = 200 px). */
        const val MAX_HINT_GAP_PX = 32f
    }
}
