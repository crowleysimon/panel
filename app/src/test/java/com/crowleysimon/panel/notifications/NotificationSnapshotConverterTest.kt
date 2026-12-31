package com.crowleysimon.panel.notifications

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationSnapshotConverterTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `bad resource becomes a safe row while valid neighbor keeps intent and body`() {
        val intent = PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        val good = Notification.Builder(context, "channel").apply {
            setContentText("neighbor")
            setContentTitle("title")
            setSmallIcon(android.R.drawable.ic_dialog_info)
            setContentIntent(intent)
        }.build()
        val bad = Notification.Builder(context, "channel").apply {
            setSmallIcon(Icon.createWithResource("missing.resource.package", 1))
        }.build()
        val items = NotificationSnapshotConverter(context).prepare(listOf(
            sbn("bad", "bad", bad),
            sbn("good", context.packageName, good),
        ))
        assertEquals(2, items.size)
        assertEquals("bad", items[0].appName)
        assertEquals("title", items[1].title)
        assertEquals("neighbor", items[1].body)
        assertSame(intent, items[1].contentIntent)
        assertNull(items[0].contentIntent)
    }

    @Test
    fun `unchanged icon and label reuse the prepared bitmap identity`() {
        val converter = NotificationSnapshotConverter(context, maxIconDimension = 12)
        val notification = Notification.Builder(context, "channel")
            .setSmallIcon(android.R.drawable.ic_dialog_info).build()
        val item = sbn("same", context.packageName, notification)
        val first = converter.prepare(listOf(item)).single()
        val second = converter.prepare(listOf(item)).single()
        assertNotNull(first.bitmap)
        assertSame(first.bitmap, second.bitmap)
    }

    @Test
    fun `partial content types preserve independently readable fields`() {
        val extras = android.os.Bundle().apply {
            putInt(Notification.EXTRA_TITLE, 42)
            putCharSequence(Notification.EXTRA_TEXT, "usable body")
        }
        val notification = Notification.Builder(context, "channel").setExtras(extras).build()
        val item = NotificationSnapshotConverter(context).prepare(listOf(sbn("partial", "missing.label", notification))).single()

        assertEquals("missing.label", item.title)
        assertEquals("usable body", item.body)
    }

    private fun sbn(key: String, packageName: String, notification: Notification): StatusBarNotification =
        StatusBarNotification(
            packageName, packageName, 1, key, 0, 0, 0,
            notification, android.os.Process.myUserHandle(), 1,
        ).also { it.setOverrideGroupKey(key) }
}
