package com.lhamacorp.lhamachat.api.message.dto;

import java.time.Instant;

public record ReactMessageResponse(String chatId, String messageId, String userId, String type, Instant createdAt) {
}
