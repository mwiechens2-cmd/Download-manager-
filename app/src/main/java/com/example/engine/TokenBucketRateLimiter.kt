package com.example.engine

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger

class TokenBucketRateLimiter {
    private val limitKbps = AtomicInteger(0)
    private val mutex = Mutex()
    private var availableTokens: Double = 0.0
    private var lastRefillNano: Long = System.nanoTime()

    fun setLimitKbps(kbps: Int) {
        limitKbps.set(kbps.coerceAtLeast(0))
    }

    suspend fun acquire(bytes: Int) {
        val kbps = limitKbps.get()
        if (kbps <= 0 || bytes <= 0) return

        val bytesPerSec = kbps * 1024.0
        val waitMs = mutex.withLock {
            val now = System.nanoTime()
            val elapsedSec = ((now - lastRefillNano).coerceAtLeast(0L)) / 1_000_000_000.0
            lastRefillNano = now
            availableTokens = (availableTokens + elapsedSec * bytesPerSec)
                .coerceAtMost(bytesPerSec) // max 1s burst

            availableTokens -= bytes.toDouble()
            if (availableTokens < 0.0) {
                ((-availableTokens / bytesPerSec) * 1000.0).toLong().coerceAtLeast(1L)
            } else {
                0L
            }
        }
        if (waitMs > 0L) {
            delay(waitMs)
        }
    }
}
