package com.lhamacorp.lhamachat.api.dto;

import java.time.Instant;

public record ChatMetadataResponse(String id, Instant lastMessageAt) {
}
