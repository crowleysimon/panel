package com.crowleysimon.panel.notifications

import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.annotation.VisibleForTesting
import dagger.hilt.android.AndroidEntryPoint
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@AndroidEntryPoint
open class NotificationListener : NotificationListenerService() {

    @Inject
    lateinit var repository: NotificationRepository

    @Inject
    lateinit var converter: NotificationSnapshotConverter

    private val preparationScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    private val preparing = AtomicBoolean(false)
    private val main = Handler(Looper.getMainLooper())
    private val retryScheduler by lazy { HandlerScheduler(main) }
    private var generation = 0L
    private var retryAttempt = 0
    private var connected = false
    private var pendingCommit: Runnable? = null

    @Volatile
    private var latestActive: List<StatusBarNotification>? = null

    @VisibleForTesting
    internal var preparationDispatcher: CoroutineDispatcher = Dispatchers.Default

    @VisibleForTesting
    internal var activeNotificationsReader: (() -> Array<StatusBarNotification>?)? = null

    override fun onListenerConnected() {
        connected = true
        instance = this
        publish()
        super.onListenerConnected()
    }

    override fun onListenerDisconnected() {
        connected = false
        if (instance === this) instance = null
        invalidateSnapshot(resetRetries = true)
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        connected = false
        invalidateSnapshot(resetRetries = true)
        preparationScope.cancel()
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun invalidateSnapshot(resetRetries: Boolean = false) {
        generation++
        latestActive = null
        cancelPendingCommit()
        if (resetRetries) retryAttempt = 0
        retryScheduler.cancel(RESYNC_TOKEN)
        repository.markSnapshotUnavailable()
    }

    private fun cancelPendingCommit() {
        pendingCommit?.let(main::removeCallbacks)
        pendingCommit = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = publish()

    override fun onNotificationRemoved(sbn: StatusBarNotification) = publish()

    /** Re-publishes the system's current notification list (post-dismiss truth check). */
    fun refreshNow() = publish()

    private fun publish() {
        // Listener callbacks can race disconnect; stale data must not start another conversion.
        if (!connected) return
        val active = try {
            (activeNotificationsReader?.invoke() ?: activeNotifications)?.asList()
        } catch (e: Exception) {
            null
        }
        if (active == null || !connected) {
            // Invalidate before becoming unavailable, including any in-flight conversion.
            if (connected) {
                invalidateSnapshot()
                scheduleResync()
            }
            return
        }
        retryScheduler.cancel(RESYNC_TOKEN)
        retryAttempt = 0
        latestActive = active.toList()
        val requestGeneration = synchronized(this) { ++generation }
        if (preparing.compareAndSet(false, true)) prepareLatest(requestGeneration)
    }

    /** Only one resource preparation and one newest pending snapshot may exist at once. */
    private fun prepareLatest(requestGeneration: Long) {
        val active = latestActive
        if (!connected || active == null) {
            preparing.set(false)
            return
        }
        preparationScope.launch(preparationDispatcher) {
            val prepared = try {
                converter.prepare(active)
            } catch (e: Exception) {
                null
            }
            val commit = Runnable {
                pendingCommit = null
                if (connected && requestGeneration == generation) {
                    if (prepared == null) {
                        invalidateSnapshot()
                        scheduleResync()
                    } else {
                        repository.replaceAll(prepared)
                    }
                }
                preparing.set(false)
                if (
                    connected && latestActive != null && requestGeneration != generation &&
                    preparing.compareAndSet(false, true)
                ) {
                    prepareLatest(generation)
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                commit.run()
            } else {
                pendingCommit = commit
                main.post(commit)
            }
        }
    }

    /** A failed read is unknown, never an authoritative empty list or forever-stale rows. */
    private fun scheduleResync() {
        if (!connected || retryAttempt >= MAX_RESYNC_ATTEMPTS) return
        retryAttempt++
        retryScheduler.schedule(RESYNC_DELAY_MS, RESYNC_TOKEN) { publish() }
    }

    companion object {
        @Volatile
        var instance: NotificationListener? = null
            private set
    }
}

internal const val RESYNC_DELAY_MS = 500L
internal const val MAX_RESYNC_ATTEMPTS = 3
private const val RESYNC_TOKEN = "notifications-resync"
