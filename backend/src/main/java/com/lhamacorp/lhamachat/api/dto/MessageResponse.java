package com.lhamacorp.lhamachat.api.dto;

import java.time.Instant;

/**
 * Response DTO for messages - contains decrypted content for API consumers
 */
public record MessageResponse(
    String id,
    String chatId,
    String userId,
    String message,      // Decrypted message content
    Instant createdAt
) {
}