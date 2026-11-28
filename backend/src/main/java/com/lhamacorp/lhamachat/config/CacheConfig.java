package com.lhamacorp.lhamachat.config;

import com.lhamacorp.lhamachat.domain.image.Image;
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

@Configuration
@EnableCaching
public class CacheConfig {

    // Images are cached with their base64 content, which can be several MB each, so the
    // image cache is bounded by total content size rather than by entry count.
    private static final long IMAGE_CACHE_MAX_CHARS = 64L * 1024 * 1024;

    @Bean
    public CacheManager cacheManager() {
        CaffeineCache decryptedMessages = build("decryptedMessages", ofMinutes(5), 500);
        CaffeineCache chatMetadata = build("chatMetadata", ofMinutes(5), 100);
        CaffeineCache current = build("current", ofMinutes(5), 100);
        CaffeineCache image = buildImageCache(ofMinutes(15), IMAGE_CACHE_MAX_CHARS);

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

    private CaffeineCache buildImageCache(Duration duration, long maxChars) {
        return new CaffeineCache("image", newBuilder()
                .expireAfterWrite(duration)
                .maximumWeight(maxChars)
                .weigher((Object key, Object value) -> value instanceof Image image && image.content() != null
                        ? (int) Math.min(Integer.MAX_VALUE, image.content().length())
                        : 1)
                .recordStats()
                .build());
    }

}
