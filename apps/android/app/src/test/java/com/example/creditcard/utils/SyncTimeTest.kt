package com.example.creditcard.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

class SyncTimeTest {
    @Test
    fun formatLocalDateTimeUsesDeviceTimeZone() {
        val originalTimeZone = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))

            assertEquals(
                "2026-06-12 20:54:41",
                SyncTime.formatLocalDateTime("2026-06-12T12:54:41.000Z")
            )
        } finally {
            TimeZone.setDefault(originalTimeZone)
        }
    }

    @Test
    fun parseMillisHandlesOffsetsAndVariableFractionalSeconds() {
        val utcZero = SyncTime.parseMillis("2026-09-01T00:00:00.000Z")
        assertEquals(utcZero, SyncTime.parseMillis("2026-09-01T08:00:00+08:00"))
        assertEquals(utcZero, SyncTime.parseMillis("2026-09-01T08:00:00+0800"))
        assertEquals(utcZero!! + 500L, SyncTime.parseMillis("2026-09-01T00:00:00.5Z"))
        assertEquals(utcZero + 123L, SyncTime.parseMillis("2026-09-01T00:00:00.123456Z"))
    }
}
