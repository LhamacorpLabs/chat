package com.lhamacorp.lhamachat.domain.image;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

@Document("images")
public record Image(@Id String id, String content, Map<String, String> metadata, String createdBy, Instant createdAt) {
}
