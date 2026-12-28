package com.lhamacorp.lhamachat.domain.presence;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** How far a user has read a chat. */
@Document("readPositions")
public record ReadPosition(@Id String id, String chatId, String userId, Instant lastReadAt) {

    public static String id(String chatId, String userId) {
        return chatId + ":" + userId;
    }
}
