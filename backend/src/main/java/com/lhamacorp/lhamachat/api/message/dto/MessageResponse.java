package com.lhamacorp.lhamachat.api.message.dto;

import com.lhamacorp.lhamachat.domain.message.ReactionType;

import java.time.Instant;
import java.util.Map;

/**
 * {@code n} sets the order messages are shown in. Of two copies of a message, the one with the
 * higher {@code version} is the newer. {@code reactions} maps user ids to their reaction.
 */
public record MessageResponse(
        String id,
        String chatId,
        long n,
        long version,
        String userId,
        String username,
        String message,
        Map<String, ReactionType> reactions,
        Instant createdAt
) {
}
