package com.lhamacorp.lhamachat.domain.message;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

/**
 * A message in the chat's log. The sending device makes up the {@code id}; {@code n} is its number
 * in the chat, which sets the order it is shown in. {@code reactions} maps user ids to theirs.
 */
@Document(ChatEntry.COLLECTION)
public record Message(
        @Id String id,
        String chatId,
        long n,
        String userId,
        String message,
        Map<String, ReactionType> reactions,
        Instant createdAt
) {
    public Message {
        reactions = reactions == null ? Map.of() : reactions;
    }
}
