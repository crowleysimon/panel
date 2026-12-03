package com.crowleysimon.panel.settings

import android.provider.Settings

data class GrantStatus(
    val notificationAccess: Boolean,
    val dndAccess: Boolean,
    val canWriteSettings: Boolean,
    val accessibilityEnabled: Boolean,
)

enum class GrantTarget { NOTIFICATION_LISTENER, DND, WRITE_SETTINGS, ACCESSIBILITY }

/** True once every grant the panel relies on is held. */
fun onboardingComplete(g: GrantStatus): Boolean =
    g.notificationAccess && g.dndAccess && g.canWriteSettings && g.accessibilityEnabled

/**
 * Whether a fresh launch should land on Setup. Only a fresh (not restored)
 * launcher entry with a grant still missing does; once onboarding is complete,
 * tapping Panel in the launcher opens the panel itself. Setup stays reachable
 * from Settings -> Open panel setup.
 */
fun launchOpensSetup(fromLauncher: Boolean, restored: Boolean, grants: GrantStatus): Boolean =
    fromLauncher && !restored && !onboardingComplete(grants)

fun grantAction(target: GrantTarget): String = when (target) {
    GrantTarget.NOTIFICATION_LISTENER -> Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
    GrantTarget.DND -> Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
    GrantTarget.WRITE_SETTINGS -> Settings.ACTION_MANAGE_WRITE_SETTINGS
    GrantTarget.ACCESSIBILITY -> Settings.ACTION_ACCESSIBILITY_SETTINGS
}
