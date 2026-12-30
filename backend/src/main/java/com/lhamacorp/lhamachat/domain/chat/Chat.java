package com.lhamacorp.lhamachat.domain.chat;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/** {@code version} is the number of the last entry in the chat's log, for clients to see that they missed one. */
@Document("chats")
public record Chat(
        @Id String id,
        String name,
        List<Member> members,
        String createdBy,
        Instant createdAt,
        Instant updatedAt,
        Instant lastMessageAt,
        Long version
) {
    public Chat {
        version = version == null ? 0L : version;
    }
}
