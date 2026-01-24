package com.lhamacorp.lhamachat.domain.message;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("favorites")
public record FavoriteMessage(@Id String id, String chatId, String messageId, String userId, Instant createdAt) {
}
