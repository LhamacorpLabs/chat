package com.lhamacorp.lhamachat.api.chat.dto;

import com.lhamacorp.lhamachat.domain.invitation.InvitationStatus;

import java.time.Instant;

/**
 * Response containing invitation code details
 */
public record InvitationResponse(
    String id,                // Invitation ID
    String code,              // The 8-character invitation code
    String chatId,            // Chat being invited to
    String chatName,          // Chat name for user convenience
    Instant createdAt,
    InvitationStatus status,
    String createdBy,         // Who created the invitation
    String usedBy             // Who used the invitation (null if unused)
) {}