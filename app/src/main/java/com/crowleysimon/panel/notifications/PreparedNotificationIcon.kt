package com.crowleysimon.panel.notifications

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable

/** Prepared, display-sized resource retained across unchanged notification snapshots. */
internal class PreparedNotificationIcon(val bitmap: Bitmap)

/** Converts at the display's size, not a third-party icon's unbounded intrinsic size. */
internal fun prepareNotificationIcon(drawable: Drawable?, maxDimension: Int): PreparedNotificationIcon? {
    if (drawable == null) return null
    val sourceWidth = drawable.intrinsicWidth
    val sourceHeight = drawable.intrinsicHeight
    val width = if (sourceWidth <= 0 || sourceHeight <= 0 || sourceWidth >= sourceHeight) {
        maxDimension
    } else {
        (sourceWidth.toLong() * maxDimension / sourceHeight).toInt().coerceIn(1, maxDimension)
    }
    val height = if (sourceWidth <= 0 || sourceHeight <= 0 || sourceHeight >= sourceWidth) {
        maxDimension
    } else {
        (sourceHeight.toLong() * maxDimension / sourceWidth).toInt().coerceIn(1, maxDimension)
    }
    // Canvas work is bounded by the prepared dimensions, never the source icon's dimensions.
    return try {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, bitmap.width, bitmap.height)
        drawable.draw(Canvas(bitmap))
        PreparedNotificationIcon(bitmap)
    } catch (e: Exception) {
        null
    }
}
