package com.lhamacorp.lhamachat.repository.chat;

import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;

import java.time.Instant;
import java.util.Optional;

public interface ChatRepositoryCustom {

    /** Adds the member unless they are already in the chat. Empty if the chat is missing or they are. */
    Optional<Chat> addMember(String chatId, Member member, Instant updatedAt);

    /** Removes the member with this id. Empty if the chat is missing. */
    Optional<Chat> removeMember(String chatId, String memberId, Instant updatedAt);
}
