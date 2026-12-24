package com.crowleysimon.panel.notifications

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PreparedNotificationIconTest {
    @Test
    fun `allocation is bounded for a huge intrinsic icon`() {
        val huge = object : Drawable() {
            override fun getIntrinsicWidth() = 50_000
            override fun getIntrinsicHeight() = 20_000
            override fun draw(canvas: Canvas) {}
            override fun setAlpha(alpha: Int) {}
            override fun setColorFilter(colorFilter: ColorFilter?) {}
            @Deprecated("required Drawable contract")
            override fun getOpacity() = PixelFormat.UNKNOWN
        }
        val prepared = prepareNotificationIcon(huge, 40)
        assertEquals(40, prepared!!.bitmap.width)
        assertEquals(16, prepared.bitmap.height)
    }

    @Test
    fun `drawing failure returns null rather than crashing snapshot preparation`() {
        val throwing = object : Drawable() {
            override fun draw(canvas: Canvas) = throw IllegalStateException("bad resource")
            override fun setAlpha(alpha: Int) {}
            override fun setColorFilter(colorFilter: ColorFilter?) {}
            @Deprecated("required Drawable contract")
            override fun getOpacity() = PixelFormat.UNKNOWN
        }
        assertNull(prepareNotificationIcon(throwing, 40))
    }
}
