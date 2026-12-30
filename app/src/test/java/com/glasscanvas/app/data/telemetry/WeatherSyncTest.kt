package com.glasscanvas.app.data.telemetry

import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WeatherSyncTest {

    private class FakeClient : WeatherHttpClient {
        var calls = 0
        var isOnline = true
        var status = 200
        override suspend fun get(url: String): WeatherHttpResponse {
            calls++
            if (!isOnline) throw IOException("offline")
            return WeatherHttpResponse(status, """{"latitude":35.7,"longitude":139.7,"current":{"temperature_2m":7.0}}""")
        }
    }

    private val tokyo = WeatherTargetKey(lat = 35.68, lon = 139.69, city = "Tokyo", useFahrenheit = false)
    private val client = FakeClient()
    private val online = MutableStateFlow(true)
    private val targets = MutableStateFlow<WeatherTargetKey?>(tokyo)

    private fun TestScope.startSync(): WeatherRepository {
        val clock = { 1_000_000L + currentTime }
        val repository = WeatherRepository(client, clockMs = clock)
        backgroundScope.launch { WeatherSync(repository, clock).run(targets, online) }
        runCurrent()
        return repository
    }

    @Test
    fun `the forecast loads as soon as the connection returns`() = runTest {
        client.isOnline = false
        online.value = false
        val repository = startSync()
        assertNull(repository.weatherFlow.value.snapshot)

        client.isOnline = true
        online.value = true
        runCurrent()
        assertNotNull(repository.weatherFlow.value.snapshot)
        assertNull(repository.weatherFlow.value.lastError)
    }

    @Test
    fun `failures are retried even without a connection change`() = runTest {
        client.isOnline = false
        val repository = startSync()
        client.isOnline = true
        advanceTimeBy(61_000L)
        assertNotNull(repository.weatherFlow.value.snapshot)
    }

    @Test
    fun `a returning connection does not break a rate limit pause`() = runTest {
        client.status = 429
        startSync()
        online.value = false
        runCurrent()
        online.value = true
        runCurrent()
        advanceTimeBy(14L * 60_000L)
        assertEquals(1, client.calls)
        advanceTimeBy(2L * 60_000L)
        assertEquals(2, client.calls)
    }

    @Test
    fun `a shown forecast refreshes every half hour`() = runTest {
        startSync()
        advanceTimeBy(29L * 60_000L)
        assertEquals(1, client.calls)
        advanceTimeBy(2L * 60_000L)
        assertEquals(2, client.calls)
    }

    @Test
    fun `nothing is fetched without a place`() = runTest {
        targets.value = tokyo.copy(lat = null, lon = null, city = "")
        startSync()
        advanceTimeBy(60L * 60_000L)
        assertEquals(0, client.calls)
    }

    @Test
    fun `retry pauses grow to a quarter of an hour`() {
        assertEquals(listOf(1L, 2L, 4L, 8L, 15L, 15L), (1..6).map { WeatherSync.nextDelayMs(it, 0L) / 60_000L })
        assertEquals(1_800_000L, WeatherSync.nextDelayMs(1, 1_800_000L))
    }
}
