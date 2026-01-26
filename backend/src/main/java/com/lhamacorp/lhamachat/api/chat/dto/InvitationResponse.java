package com.lhamacorp.lhamachat.api.chat.dto;

import com.lhamacorp.lhamachat.domain.invitation.InvitationStatus;

import java.time.Instant;

/**
 * Response containing invitation code details
 */
public record InvitationResponse(
    String id,
    String code,
    String chatId,
    String chatName,
    Instant createdAt,
    InvitationStatus status,
    String createdBy,
    String usedBy
) {}