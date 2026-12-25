package com.lhamacorp.lhamachat.config;

import com.github.benmanes.caffeine.cache.Cache;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static com.github.benmanes.caffeine.cache.Caffeine.newBuilder;

/** Counts events per key in a fixed window that starts at the first one. Kept in memory, per instance. */
public class RateLimiter {

    private final int limit;
    private final Cache<String, AtomicInteger> counts;

    public RateLimiter(int limit, Duration window) {
        this.limit = limit;
        this.counts = newBuilder().expireAfterWrite(window).maximumSize(10_000).build();
    }

    /** Counts one event and says whether it is still within the limit. */
    public boolean tryAcquire(String key) {
        return counts.get(key, k -> new AtomicInteger()).incrementAndGet() <= limit;
    }

    public boolean isExhausted(String key) {
        AtomicInteger count = counts.getIfPresent(key);
        return count != null && count.get() >= limit;
    }

}
