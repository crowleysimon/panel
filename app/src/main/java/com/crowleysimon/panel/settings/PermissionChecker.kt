package com.crowleysimon.panel.settings

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.crowleysimon.panel.notifications.listenerEnabled
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Must match the manifest entry of the KeyInterceptor service. */
private const val INTERCEPTOR_CLASS = "com.crowleysimon.panel.key.KeyInterceptor"

@Singleton
class PermissionChecker @Inject constructor(@ApplicationContext private val context: Context) {

    fun check(): GrantStatus {
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val accessibilityManager = context.getSystemService(AccessibilityManager::class.java)
        val listeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners",
        )
        val target = ComponentName(context.packageName, INTERCEPTOR_CLASS)
        val accessibilityOn = accessibilityManager.isEnabled &&
            accessibilityManager
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                // Compared as components, not as a string prefix. The platform
                // reports a service inside its own package by its *short*
                // flattened id ("pkg/.key.KeyInterceptor"), so matching
                // "pkg/pkg.Class" never hit and the accessibility grant read as
                // permanently pending. unflattenFromString expands either form
                // back to the same component, so this is correct whichever the
                // platform hands us.
                .any { service ->
                    ComponentName.unflattenFromString(service.id.toString()) == target
                }
        return GrantStatus(
            notificationAccess = listenerEnabled(listeners, context.packageName),
            dndAccess = notificationManager.isNotificationPolicyAccessGranted,
            canWriteSettings = Settings.System.canWrite(context),
            accessibilityEnabled = accessibilityOn,
        )
    }
}
