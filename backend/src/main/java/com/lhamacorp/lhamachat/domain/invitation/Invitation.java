package com.lhamacorp.lhamachat.domain.invitation;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("invitations")
public record Invitation(
        @Id String id,
        String code,
        String chatId,
        String createdBy,
        Instant createdAt,
        InvitationStatus status,
        String usedBy
) {
}