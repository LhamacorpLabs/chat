package com.lhamacorp.lhamachat.config;

import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.List;

import static com.github.benmanes.caffeine.cache.Caffeine.newBuilder;
import static java.time.Duration.ofMinutes;
import static java.time.Duration.ofSeconds;

@Configuration
@EnableCaching
public class CacheConfig {

    @Bean
    public CacheManager cacheManager() {
        CaffeineCache decryptedMessages = build("decryptedMessages", ofSeconds(300), 5000);
        CaffeineCache chatMetadata = build("chatMetadata", ofSeconds(300), 5000);
        CaffeineCache current = build("current", ofSeconds(300), 1000);
        CaffeineCache image = build("image", ofMinutes(60), 100);

        SimpleCacheManager manager = new SimpleCacheManager();
        manager.setCaches(List.of(decryptedMessages, chatMetadata, current, image));
        return manager;
    }

    private CaffeineCache build(String name, Duration duration, long size) {
        return new CaffeineCache(name, newBuilder()
                .expireAfterWrite(duration)
                .maximumSize(size)
                .recordStats()
                .build());
    }

}