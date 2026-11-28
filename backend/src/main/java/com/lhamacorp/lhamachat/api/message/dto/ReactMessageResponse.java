package com.lhamacorp.lhamachat.api.message.dto;

import com.lhamacorp.lhamachat.domain.message.ReactMessage;

import java.time.Instant;

public record ReactMessageResponse(String chatId, String messageId, String userId, String type, Instant createdAt) {

    public static ReactMessageResponse from(ReactMessage react) {
        return new ReactMessageResponse(react.chatId(), react.messageId(), react.userId(), react.type().toString(), react.createdAt());
    }
}
