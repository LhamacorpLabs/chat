package com.lhamacorp.lhamachat.api.message.dto;

import com.lhamacorp.lhamachat.domain.message.FavoriteMessage;

import java.time.Instant;

public record FavoriteMessageResponse(String chatId, String messageId, Instant createdAt) {

    public static FavoriteMessageResponse from(FavoriteMessage favorite) {
        return new FavoriteMessageResponse(favorite.chatId(), favorite.messageId(), favorite.createdAt());
    }
}
