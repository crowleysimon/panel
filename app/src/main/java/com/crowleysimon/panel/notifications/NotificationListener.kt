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

    @Volatile
    private var latestActive: List<StatusBarNotification> = emptyList()

    @VisibleForTesting
    internal var preparationDispatcher: CoroutineDispatcher = Dispatchers.Default

    @VisibleForTesting
    internal var activeNotificationsReader: (() -> Array<StatusBarNotification>?)? = null

    override fun onListenerConnected() {
        instance = this
        publish()
        super.onListenerConnected()
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        generation++
        retryAttempt = 0
        retryScheduler.cancel(RESYNC_TOKEN)
        repository.markSnapshotUnavailable()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        generation++
        retryScheduler.cancel(RESYNC_TOKEN)
        preparationScope.cancel()
        if (instance === this) instance = null
        repository.markSnapshotUnavailable()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = publish()

    override fun onNotificationRemoved(sbn: StatusBarNotification) = publish()

    /** Re-publishes the system's current notification list (post-dismiss truth check). */
    fun refreshNow() = publish()

    private fun publish() {
        val active = try {
            (activeNotificationsReader?.invoke() ?: activeNotifications)?.asList()
        } catch (e: Exception) {
            null
        }
        if (active == null) {
            repository.markSnapshotUnavailable()
            scheduleResync()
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
        preparationScope.launch(preparationDispatcher) {
            val prepared = try {
                converter.prepare(active)
            } catch (e: Exception) {
                null
            }
            val commit = {
                if (requestGeneration == generation) {
                    if (prepared == null) {
                        repository.markSnapshotUnavailable()
                        scheduleResync()
                    } else {
                        repository.replaceAll(prepared)
                    }
                }
                preparing.set(false)
                if (requestGeneration != generation && preparing.compareAndSet(false, true)) {
                    prepareLatest(generation)
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) commit() else main.post(commit)
        }
    }

    /** A failed read is unknown, never an authoritative empty list or forever-stale rows. */
    private fun scheduleResync() {
        if (retryAttempt >= MAX_RESYNC_ATTEMPTS) return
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
