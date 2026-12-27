package com.lhamacorp.lhamachat.domain.push;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Document("pushSubscriptions")
public record PushSubscription(
        @Id String endpoint,
        String userId,
        String p256dh,
        String auth,
        List<String> mutedChatIds,
        Boolean hidePreview,
        Instant updatedAt
) {
}
