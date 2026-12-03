package com.crowleysimon.panel.setup

import android.view.KeyEvent
import com.crowleysimon.panel.R
import com.crowleysimon.panel.settings.GrantStatus
import com.crowleysimon.panel.settings.GrantTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SetupLogicTest {

    private val allGranted = GrantStatus(
        notificationAccess = true,
        dndAccess = true,
        canWriteSettings = true,
        accessibilityEnabled = true,
    )

    private val fresh = SetupUiState(
        grants = allGranted,
        learningActive = false,
        learnedKey = null,
        savedKey = -1,
    )

    @Test
    fun `grant rows open their matching settings screens`() {
        assertEquals(SetupOutcome.OpenGrant(GrantTarget.NOTIFICATION_LISTENER), setupActivate(fresh, 0))
        assertEquals(SetupOutcome.OpenGrant(GrantTarget.DND), setupActivate(fresh, 1))
        assertEquals(SetupOutcome.OpenGrant(GrantTarget.WRITE_SETTINGS), setupActivate(fresh, 2))
        assertEquals(SetupOutcome.OpenGrant(GrantTarget.ACCESSIBILITY), setupActivate(fresh, 3))
    }

    @Test
    fun `key row starts learning when idle`() {
        assertEquals(SetupOutcome.StartLearning, setupActivate(fresh, 4))
    }

    @Test
    fun `key row opens the accessibility grant instead of learning when it is off`() {
        val missingAccessibility = fresh.copy(
            grants = allGranted.copy(accessibilityEnabled = false),
        )

        assertEquals(
            SetupOutcome.OpenGrant(GrantTarget.ACCESSIBILITY),
            setupActivate(missingAccessibility, 4),
        )
    }

    @Test
    fun `the fifth row opens the accessibility grant rather than learning until it is granted`() {
        val missingAccessibility = fresh.copy(
            grants = allGranted.copy(accessibilityEnabled = false),
        )

        assertEquals(
            SetupOutcome.OpenGrant(GrantTarget.ACCESSIBILITY),
            setupActivate(missingAccessibility, 4),
        )
        assertNotEquals(SetupOutcome.StartLearning, setupActivate(missingAccessibility, 4))
    }

    @Test
    fun `key row saves once a key was learned`() {
        val learning = fresh.copy(learningActive = true, learnedKey = KeyEvent.KEYCODE_MENU)
        assertEquals(SetupOutcome.SaveLearning(KeyEvent.KEYCODE_MENU), setupActivate(learning, 4))
    }

    @Test
    fun `key row stops learning while waiting for a key`() {
        val learning = fresh.copy(learningActive = true, learnedKey = null)
        assertEquals(SetupOutcome.StopLearning, setupActivate(learning, 4))
    }

    @Test
    fun `out of range rows do nothing`() {
        assertEquals(SetupOutcome.None, setupActivate(fresh, 5))
        assertEquals(SetupOutcome.None, setupActivate(fresh, -1))
    }

    @Test
    fun `row count matches the five setup rows`() {
        assertEquals(5, SETUP_ROW_COUNT)
    }

    @Test
    fun `key labels are string resources with a translatable unknown fallback`() {
        assertEquals(R.string.key_enter, keyLabelRes(KeyEvent.KEYCODE_ENTER))
        assertEquals(R.string.key_enter, keyLabelRes(KeyEvent.KEYCODE_NUMPAD_ENTER))
        assertEquals(R.string.key_ok, keyLabelRes(KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals(R.string.key_menu, keyLabelRes(KeyEvent.KEYCODE_MENU))
        assertEquals(R.string.key_volume_up, keyLabelRes(KeyEvent.KEYCODE_VOLUME_UP))
        assertEquals(R.string.key_volume_down, keyLabelRes(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertEquals(R.string.key_volume_mute, keyLabelRes(KeyEvent.KEYCODE_VOLUME_MUTE))
        assertEquals(R.string.key_camera, keyLabelRes(KeyEvent.KEYCODE_CAMERA))
        assertEquals(R.string.key_headset, keyLabelRes(KeyEvent.KEYCODE_HEADSETHOOK))
        assertEquals(R.string.key_call, keyLabelRes(KeyEvent.KEYCODE_CALL))
        assertEquals(R.string.key_end_call, keyLabelRes(KeyEvent.KEYCODE_ENDCALL))
        assertEquals(R.string.key_home, keyLabelRes(KeyEvent.KEYCODE_HOME))
        assertEquals(R.string.key_back, keyLabelRes(KeyEvent.KEYCODE_BACK))
        assertEquals(R.string.key_power, keyLabelRes(KeyEvent.KEYCODE_POWER))
        assertEquals(R.string.key_star, keyLabelRes(KeyEvent.KEYCODE_STAR))
        assertEquals(R.string.key_pound, keyLabelRes(KeyEvent.KEYCODE_POUND))
        assertEquals(R.string.key_unknown, keyLabelRes(KeyEvent.KEYCODE_F1))
    }
}
