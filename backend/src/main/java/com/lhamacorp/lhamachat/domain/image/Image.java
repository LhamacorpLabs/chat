package com.lhamacorp.lhamachat.domain.image;

import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

/**
 * {@code chatId} and {@code messageId} are set once a message references the image; until then
 * only the uploader can read it. {@code encrypted} is null for images stored before encryption.
 */
@Document("images")
public record Image(@Id String id,
                    String content,
                    Map<String, String> metadata,
                    String createdBy,
                    Instant createdAt,
                    @JsonIgnore String chatId,
                    @JsonIgnore String messageId,
                    @JsonIgnore Boolean encrypted) {

    public Image withContent(String newContent) {
        return new Image(id, newContent, metadata, createdBy, createdAt, chatId, messageId, encrypted);
    }
}
