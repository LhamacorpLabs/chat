package com.lhamacorp.lhamachat.api.dto;

import java.time.Instant;

public record MessageResponse(
        String id,
        String chatId,
        String userId,
        String message,
        Instant createdAt
) {
}