package com.lhamacorp.lhamachat.api.chat.dto;

import java.time.Instant;

public record ChatMetadataResponse(String id, Instant lastMessageAt) {
}
