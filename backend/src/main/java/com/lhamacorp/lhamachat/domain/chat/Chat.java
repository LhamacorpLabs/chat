package com.lhamacorp.lhamachat.domain.chat;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Document("chats")
public record Chat(
        @Id String id,
        String name,
        List<Member> members,
        String createdBy,
        Instant createdAt,
        Instant updatedAt,
        Instant lastMessageAt
) {
}
