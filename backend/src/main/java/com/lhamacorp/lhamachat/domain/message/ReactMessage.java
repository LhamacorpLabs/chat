package com.lhamacorp.lhamachat.domain.message;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("reacts")
public record ReactMessage(@Id String id, String chatId, String messageId, String userId, Type type, Instant createdAt) {

    public enum Type {
        LIKE, LOVE, FUNNY
    }

}
