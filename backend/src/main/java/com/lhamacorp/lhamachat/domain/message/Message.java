package com.lhamacorp.lhamachat.domain.message;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("messages")
public record Message(
        @Id String id,
        String chatId,
        String userId,
        String message,
        Instant createdAt
) {
}
