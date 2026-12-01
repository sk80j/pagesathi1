package com.example.security

import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory sliding-window rate limiter protecting auth, webhook processing,
 * password resets, and Smart Tracking link generation against abuse.
 */
class RateLimiter {
    private val buckets = ConcurrentHashMap<String, ArrayDeque<Long>>()

    fun allow(key: String, maxRequests: Int, windowMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        val deque = buckets.computeIfAbsent(key) { ArrayDeque() }
        synchronized(deque) {
            val cutoff = nowMs - windowMs
            while (deque.isNotEmpty() && deque.first() < cutoff) {
                deque.removeFirst()
            }
            if (deque.size >= maxRequests) {
                return false
            }
            deque.addLast(nowMs)
            return true
        }
    }

    fun remainingAttempts(key: String, maxRequests: Int, windowMs: Long, nowMs: Long = System.currentTimeMillis()): Int {
        val deque = buckets[key] ?: return maxRequests
        synchronized(deque) {
            val cutoff = nowMs - windowMs
            while (deque.isNotEmpty() && deque.first() < cutoff) {
                deque.removeFirst()
            }
            return (maxRequests - deque.size).coerceAtLeast(0)
        }
    }
}
