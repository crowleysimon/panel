package com.crowleysimon.panel.settings

import android.provider.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingTest {

    private fun grants(
        notification: Boolean = true,
        dnd: Boolean = true,
        write: Boolean = true,
        accessibility: Boolean = true,
    ) = GrantStatus(notification, dnd, write, accessibility)

    @Test
    fun `onboarding is complete only when all four grants are present`() {
        assertTrue(onboardingComplete(grants()))
        assertFalse(onboardingComplete(grants(notification = false)))
        assertFalse(onboardingComplete(grants(dnd = false)))
        assertFalse(onboardingComplete(grants(write = false)))
        assertFalse(onboardingComplete(grants(accessibility = false)))
    }

    @Test
    fun `a fresh launcher entry opens Setup only while a grant is missing`() {
        assertTrue(launchOpensSetup(fromLauncher = true, restored = false, grants(dnd = false)))
        assertFalse(launchOpensSetup(fromLauncher = true, restored = false, grants()))
    }

    @Test
    fun `restored or non-launcher entries never push Setup`() {
        assertFalse(launchOpensSetup(fromLauncher = true, restored = true, grants(dnd = false)))
        assertFalse(launchOpensSetup(fromLauncher = false, restored = false, grants(dnd = false)))
    }

    @Test
    fun `grant actions map to the documented settings intents`() {
        assertEquals(
            Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
            grantAction(GrantTarget.NOTIFICATION_LISTENER),
        )
        assertEquals(
            Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS,
            grantAction(GrantTarget.DND),
        )
        assertEquals(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            grantAction(GrantTarget.WRITE_SETTINGS),
        )
        assertEquals(
            Settings.ACTION_ACCESSIBILITY_SETTINGS,
            grantAction(GrantTarget.ACCESSIBILITY),
        )
    }
}
