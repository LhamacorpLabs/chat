package com.lhamacorp.lhamachat.api.message.dto;

import java.time.Instant;

public record FavoriteMessageResponse(String chatId, String messageId, Instant createdAt) {
}
