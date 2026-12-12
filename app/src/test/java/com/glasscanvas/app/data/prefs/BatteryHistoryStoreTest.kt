package com.glasscanvas.app.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryHistoryStoreTest {

    @Test
    fun `append prunes samples older than 24 hours`() {
        val now = 1_700_000_000_000L
        val stale = BatterySample(
            epochMs = now - BatteryHistoryReducer.WINDOW_MS - 1_000L,
            percent = 95,
            isCharging = false
        )
        val recent = BatterySample(
            epochMs = now - 60_000L,
            percent = 70,
            isCharging = false
        )
        val result = BatteryHistoryReducer.append(
            existing = listOf(stale, recent),
            sample = BatterySample(epochMs = now, percent = 65, isCharging = false)
        )
        assertEquals(2, result.size)
        assertEquals(recent.epochMs, result.first().epochMs)
        assertEquals(now, result.last().epochMs)
    }

    @Test
    fun `append throttles small changes within minimum interval`() {
        val t0 = 1_700_000_000_000L
        val first = BatterySample(epochMs = t0, percent = 80, isCharging = false)

        val throttled = BatteryHistoryReducer.append(
            existing = listOf(first),
            sample = BatterySample(epochMs = t0 + 60_000L, percent = 79, isCharging = false)
        )
        assertEquals(1, throttled.size)

        val percentJump = BatteryHistoryReducer.append(
            existing = listOf(first),
            sample = BatterySample(epochMs = t0 + 60_000L, percent = 78, isCharging = false)
        )
        assertEquals(2, percentJump.size)

        val stateChange = BatteryHistoryReducer.append(
            existing = listOf(first),
            sample = BatterySample(epochMs = t0 + 60_000L, percent = 80, isCharging = true)
        )
        assertEquals(2, stateChange.size)

        val intervalElapsed = BatteryHistoryReducer.append(
            existing = listOf(first),
            sample = BatterySample(
                epochMs = t0 + BatteryHistoryReducer.MIN_INTERVAL_MS,
                percent = 80,
                isCharging = false
            )
        )
        assertEquals(2, intervalElapsed.size)
    }

    @Test
    fun `append caps history at 144 samples`() {
        var samples = emptyList<BatterySample>()
        val base = 1_700_000_000_000L
        for (i in 0 until 160) {
            samples = BatteryHistoryReducer.append(
                existing = samples,
                sample = BatterySample(
                    epochMs = base + i * BatteryHistoryReducer.MIN_INTERVAL_MS,
                    percent = 100 - (i % 80),
                    isCharging = i % 2 == 0
                )
            )
        }
        assertEquals(BatteryHistoryReducer.MAX_SAMPLES, samples.size)
    }
}
