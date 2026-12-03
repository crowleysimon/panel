package com.crowleysimon.panel.panel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * relativeTimestamp resolves its output through string resources, so it needs a
 * real Context. The pure arithmetic behind it is covered by KeyHandlingTest.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class RelativeTimestampTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun at(now: Long, postTime: Long) =
        relativeTimestamp(context = context, now = now, postTime = postTime)

    @Test
    fun formatsNowMinutesHoursAndDays() {
        assertEquals("now", at(now = 1_000_000L, postTime = 1_000_000L))
        assertEquals("now", at(now = 1_059_999L, postTime = 1_000_000L))
        assertEquals("1m", at(now = 1_060_000L, postTime = 1_000_000L))
        assertEquals("1h", at(now = 1_000_000L + 3_600_000L, postTime = 1_000_000L))
        assertEquals("2d", at(now = 1_000_000L + 172_800_000L, postTime = 1_000_000L))
    }

    @Test
    fun clampsFuturePostTimesToNow() {
        assertEquals("now", at(now = 1_000_000L, postTime = 2_000_000L))
    }

    @Test
    fun outputComesFromResources() {
        // Guards the s5 rule: the strings must resolve through resources, not be
        // literals. Renaming a resource without updating the call site fails here.
        assertEquals(context.getString(com.crowleysimon.panel.R.string.time_now), at(1_000_000L, 1_000_000L))
        assertEquals(
            context.getString(com.crowleysimon.panel.R.string.time_minutes_short, 5),
            at(now = 1_000_000L + 300_000L, postTime = 1_000_000L),
        )
    }
}
