package com.lhamacorp.lhamachat.domain.push;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/**
 * One browser or installed app that asked for notifications. The endpoint is the id,
 * so a device belongs to whoever subscribed from it last.
 */
@Document("pushSubscriptions")
public record PushSubscription(
        @Id String endpoint,
        String userId,
        String p256dh,
        String auth,
        List<String> mutedChatIds,
        Instant updatedAt
) {
}
