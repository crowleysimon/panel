package com.crowleysimon.panel.notifications

import android.content.Context
import android.os.Looper
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class)
class NotificationEnumerationFailureTest {
    @get:Rule val hiltRule = HiltAndroidRule(this)
    private var service: FailingListener? = null

    @After
    fun tearDown() {
        service?.onListenerDisconnected()
        service?.onDestroy()
    }

    @Test
    fun `enumeration failure drops actionability and resynchronizes a bounded number of times`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val listener = Robolectric.buildService(FailingListener::class.java).create().get().also {
            service = it
            it.repository.replaceAll(listOf(NotificationItem(
                "old", "app", null, "old", "old", 1,
            )))
            it.converter = NotificationSnapshotConverter(context)
        }
        listener.onListenerConnected()
        eventually { listener.repository.items.value.isEmpty() }

        assertFalse(listener.repository.snapshotAvailable.value)
        shadowOf(Looper.getMainLooper()).idle()
        val initial = listener.enumerations.get()
        repeat(8) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5)) }
        assertEquals("bounded retries after the initial read", initial + MAX_RESYNC_ATTEMPTS, listener.enumerations.get())
        assertFalse(listener.repository.snapshotAvailable.value)
    }

    private fun eventually(predicate: () -> Boolean) {
        repeat(250) {
            shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(10)
        }
        throw AssertionError("asynchronous snapshot did not arrive")
    }
}

class FailingListener : NotificationListener() {
    val enumerations = AtomicInteger()
    override fun getActiveNotifications(): Array<StatusBarNotification> {
        enumerations.incrementAndGet()
        throw SecurityException("injected enumeration failure")
    }
}
