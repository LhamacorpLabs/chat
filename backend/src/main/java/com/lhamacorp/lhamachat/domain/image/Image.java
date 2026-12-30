package com.lhamacorp.lhamachat.domain.image;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Until a message references the image, {@code chatId} and {@code messageId} are missing, only the
 * uploader can read it, and MongoDB deletes it some time after {@code unusedSince}.
 * {@code encrypted} says whether the content is.
 */
@Document("images")
public record Image(@Id String id,
                    byte[] content,
                    String contentType,
                    String filename,
                    String createdBy,
                    Instant createdAt,
                    Instant unusedSince,
                    String chatId,
                    String messageId,
                    boolean encrypted) {

    public Image withContent(byte[] newContent) {
        return new Image(id, newContent, contentType, filename, createdBy, createdAt, unusedSince, chatId, messageId, encrypted);
    }
}
