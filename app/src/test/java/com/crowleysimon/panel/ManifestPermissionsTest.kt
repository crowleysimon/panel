package com.crowleysimon.panel

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Install-time permissions the *merged* manifest must carry, read back through
 * the PackageManager rather than the source file so an AGP merge that drops the
 * declaration is caught too.
 *
 * `ACCESS_NOTIFICATION_POLICY` is what puts an app in Settings > Do Not Disturb
 * access. Without it the setup row can open that list (it deep-links to
 * `ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS`) but Panel is not in it, so
 * the grant can never be held, the quick-settings DND toggle stays disabled,
 * and onboarding can never complete.
 */
@RunWith(RobolectricTestRunner::class)
class ManifestPermissionsTest {
    @Test
    fun the_merged_manifest_requests_notification_policy_access() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
        )

        assertTrue(
            "${Manifest.permission.ACCESS_NOTIFICATION_POLICY} must be in the merged manifest, " +
                "got ${info.requestedPermissions?.toList()}",
            info.requestedPermissions?.contains(Manifest.permission.ACCESS_NOTIFICATION_POLICY) == true,
        )
    }
}
