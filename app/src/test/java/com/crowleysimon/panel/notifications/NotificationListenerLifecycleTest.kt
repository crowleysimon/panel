package com.crowleysimon.panel.notifications

import android.app.Notification
import android.content.Context
import android.os.Looper
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.Closeable
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [34])
class NotificationListenerLifecycleTest {
    @get:Rule val hiltRule = HiltAndroidRule(this)

    private var listener: NotificationListener? = null

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @After
    fun tearDown() {
        listener?.onListenerDisconnected()
        listener?.onDestroy()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `disconnect blocks old commits and a newest-state restart from stale conversion`() {
        val active = Notification()
        val row = notification("current", active)
        val enumerations = AtomicInteger()
        val gate = GatedDispatcher().apply { listener = listener(this) }
        listener!!.activeNotificationsReader = {
            enumerations.incrementAndGet()
            arrayOf(row)
        }
        listener!!.repository.replaceAll(listOf(item("old")))

        listener!!.onListenerConnected()
        gate.awaitEntered()
        listener!!.onListenerDisconnected()

        // Even an explicitly delivered late event/refresh cannot enumerate while disconnected.
        listener!!.onNotificationPosted(row)
        listener!!.refreshNow()
        gate.releaseAndAwaitExit()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("no stale follow-up conversion or disconnected enumeration", 1, gate.dispatches.get())
        assertEquals(1, enumerations.get())
        assertFalse(listener!!.repository.snapshotAvailable.value)
        assertTrue("neither the old nor converted row may return", listener!!.repository.items.value.isEmpty())
        gate.close()
    }

    @Test
    fun `enumeration failure invalidates an active conversion before going unavailable`() {
        val row = notification("in-flight", Notification())
        val enumerations = AtomicInteger()
        val gate = GatedDispatcher().apply { listener = listener(this) }
        listener!!.activeNotificationsReader = {
            if (enumerations.incrementAndGet() == 1) arrayOf(row) else throw SecurityException("injected")
        }

        listener!!.onListenerConnected()
        gate.awaitEntered()
        listener!!.refreshNow()
        assertFalse(listener!!.repository.snapshotAvailable.value)
        assertTrue(listener!!.repository.items.value.isEmpty())

        gate.releaseAndAwaitExit()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("old conversion must not prepare the stale list under the new generation", 1, gate.dispatches.get())
        assertFalse(listener!!.repository.snapshotAvailable.value)
        assertTrue(listener!!.repository.items.value.isEmpty())

        repeat(4) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1)) }
        assertEquals("only bounded fresh reads are allowed, not stale rescheduling", 5, enumerations.get())
        assertFalse(listener!!.repository.snapshotAvailable.value)
        gate.close()
    }

    @Test
    fun `destroy removes a conversion commit that is already posted to main`() {
        val gate = GatedDispatcher().apply { listener = listener(this) }
        listener!!.activeNotificationsReader = { arrayOf(notification("late", Notification())) }
        listener!!.onListenerConnected()
        gate.awaitEntered()

        gate.releaseAndAwaitExit()
        // The worker has returned, so its repository commit is now on the main queue.
        listener!!.onDestroy()
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(listener!!.repository.snapshotAvailable.value)
        assertTrue("a destroyed listener must never repopulate the singleton", listener!!.repository.items.value.isEmpty())
        gate.close()
    }

    private fun listener(dispatcher: CoroutineDispatcher): NotificationListener =
        Robolectric.buildService(NotificationListener::class.java).create().get().also {
            it.converter = NotificationSnapshotConverter(ApplicationProvider.getApplicationContext())
            it.preparationDispatcher = dispatcher
        }

    private fun notification(key: String, notification: Notification): StatusBarNotification =
        StatusBarNotification(
            "com.example", "com.example", 1, key, 0, 0, 0,
            notification, android.os.Process.myUserHandle(), 1,
        )

    private fun item(key: String) = NotificationItem(
        key = key, appName = "app", icon = null, title = key, body = "", postTime = 1,
    )

    /** Stops immediately before conversion and signals only after its main commit was posted. */
    private class GatedDispatcher : CoroutineDispatcher(), Closeable {
        private val executor = Executors.newSingleThreadExecutor()
        private val entered = CountDownLatch(1)
        private val release = CountDownLatch(1)
        private val exited = CountDownLatch(1)
        val dispatches = AtomicInteger()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatches.incrementAndGet()
            executor.execute {
                entered.countDown()
                if (!release.await(10, TimeUnit.SECONDS)) return@execute
                block.run()
                exited.countDown()
            }
        }

        fun awaitEntered() {
            assertTrue("conversion must start", entered.await(10, TimeUnit.SECONDS))
        }

        fun releaseAndAwaitExit() {
            release.countDown()
            assertTrue("conversion and main-queue handoff must finish", exited.await(10, TimeUnit.SECONDS))
        }

        override fun close() {
            release.countDown()
            executor.shutdownNow()
        }
    }
}
