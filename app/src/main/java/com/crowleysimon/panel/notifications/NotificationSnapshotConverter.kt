package com.crowleysimon.panel.notifications

import android.app.Notification
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.notification.StatusBarNotification
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Converts third-party resources without allowing one bad item to erase its neighbours. */
@Singleton
class NotificationSnapshotConverter internal constructor(
    @ApplicationContext private val context: Context,
    private val maxIconDimension: Int,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context, 128)
    private data class CachedResources(
        val postTime: Long,
        val appName: String,
        val icon: PreparedNotificationIcon?,
        val smallIcon: Icon?,
    )

    /** Prepared identities let Compose avoid re-decoding unchanged icons. */
    private val resources = object : LinkedHashMap<String, CachedResources>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, CachedResources>) = size > 64
    }

    /** Called by the service's serialized background preparer, not once per Compose row. */
    @Synchronized
    fun prepare(active: List<StatusBarNotification>): List<NotificationItem> {
        val converted = active.map(::convertSafely)
        val liveKeys = active.mapTo(mutableSetOf(), ::keyFor)
        resources.keys.retainAll(liveKeys)
        return converted
    }

    private fun keyFor(sbn: StatusBarNotification): String = try {
        sbn.key
    } catch (e: Exception) {
        "${try { sbn.packageName } catch (ignored: Exception) { "" }}/${try { sbn.id } catch (ignored: Exception) { 0 }}"
    }

    private fun convertSafely(sbn: StatusBarNotification): NotificationItem {
        val fallbackPackage = try { sbn.packageName } catch (e: Exception) { "" }
        val key = keyFor(sbn)
        val postTime = try { sbn.postTime } catch (e: Exception) { 0L }
        val resource = try {
            sbn.cachedResources(key, postTime)
        } catch (e: Exception) {
            CachedResources(postTime, fallbackPackage, null, null)
        }
        val title = try {
            sbn.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        } catch (e: Exception) { null }
        val body = try {
            sbn.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        } catch (e: Exception) { null }
        return try {
            NotificationItem(
                key = key,
                appName = resource.appName,
                icon = null,
                bitmap = resource.icon?.bitmap,
                title = title ?: resource.appName,
                body = body ?: "",
                postTime = postTime,
                flags = sbn.notification.flags,
                contentIntent = sbn.notification.contentIntent,
            )
        } catch (e: Exception) {
            // Never log third-party notification data on failure.
            NotificationItem(
                key = key,
                appName = resource.appName,
                icon = null,
                title = title ?: resource.appName,
                body = body ?: "",
                postTime = postTime,
            )
        }
    }

    private fun StatusBarNotification.cachedResources(key: String, postTime: Long): CachedResources {
        val previous = resources[key]
        val smallIcon = try { notification.smallIcon } catch (e: Exception) { null }
        if (previous?.postTime == postTime && sameIcon(previous.smallIcon, smallIcon)) return previous
        val appName = try {
            context.packageManager.getApplicationLabel(
                context.packageManager.getApplicationInfo(packageName, 0),
            ).toString().takeIf { it.isNotBlank() } ?: packageName
        } catch (e: Exception) { packageName }
        val icon = try { smallIcon?.loadDrawable(context) } catch (e: Exception) { null }
        val prepared = try { prepareNotificationIcon(icon, maxIconDimension) } catch (e: Exception) { null }
        return CachedResources(postTime, appName, prepared, smallIcon).also { resources[key] = it }
    }

    private fun sameIcon(first: Icon?, second: Icon?): Boolean = when {
        first == null || second == null -> first == second
        Build.VERSION.SDK_INT < Build.VERSION_CODES.P -> first == second
        else -> try { first == second } catch (e: Exception) { false }
    }
}
