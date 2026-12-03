package com.crowleysimon.panel.testing

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class MutableClock(
    private var instant: Instant,
    private val zone: ZoneId = ZoneOffset.UTC,
) : Clock() {
    override fun getZone(): ZoneId = zone
    override fun withZone(zone: ZoneId): Clock = MutableClock(instant, zone)
    override fun instant(): Instant = instant
    fun advanceByMillis(ms: Long) {
        instant = instant.plusMillis(ms)
    }

    fun setTo(newInstant: Instant) {
        instant = newInstant
    }
}
