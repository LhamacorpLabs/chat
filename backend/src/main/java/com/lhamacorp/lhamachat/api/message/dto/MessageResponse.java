package com.lhamacorp.lhamachat.api.message.dto;

import java.time.Instant;

public record MessageResponse(
        String id,
        String chatId,
        String userId,
        String username,
        String message,
        Instant createdAt
) {
}