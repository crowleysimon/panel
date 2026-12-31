package com.crowleysimon.panel.notifications

import android.app.PendingIntent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable

data class NotificationItem(
    val key: String,
    val appName: String,
    val icon: Drawable?,
    val title: String,
    val body: String,
    val postTime: Long,
    val flags: Int = 0,
    val contentIntent: PendingIntent? = null,
    /** Display-sized bitmap prepared off-callback; null until preparation succeeds. */
    val bitmap: Bitmap? = null,
)
