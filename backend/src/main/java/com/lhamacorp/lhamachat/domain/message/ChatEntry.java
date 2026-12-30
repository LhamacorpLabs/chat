package com.lhamacorp.lhamachat.domain.message;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * What every entry in a chat's log has: a number that is never reused. An entry is either a
 * {@link Message}, or says that the message in {@code changes} was changed.
 */
@Document(ChatEntry.COLLECTION)
public record ChatEntry(@Id String id, String chatId, long n, String changes) {

    public static final String COLLECTION = "chat_log";

    public String messageId() {
        return changes == null ? id : changes;
    }
}
