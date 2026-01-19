package com.lhamacorp.lhamachat.service;

import com.github.f4b6a3.ulid.Ulid;
import com.lhamacorp.lhamachat.api.dto.InvitationResponse;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.Chat;
import com.lhamacorp.lhamachat.domain.Member;
import com.lhamacorp.lhamachat.exception.ForbiddenException;
import com.lhamacorp.lhamachat.exception.NotFoundException;
import com.lhamacorp.lhamachat.repository.ChatRepository;
import com.lhamacorp.lhamachat.repository.MessageRepository;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

import static com.github.f4b6a3.ulid.UlidCreator.getUlid;
import static java.time.Instant.now;

@Service
@AllArgsConstructor
public class ChatService {

    private final ChatRepository repository;
    private final MessageRepository messageRepository;
    private final InvitationService invitationService;

    private static final String FORBIDDEN_ERROR = "You cannot execute this operation";

    public List<Chat> get() {
        UserContext currentUser = UserContextHolder.get();
        return repository.findByMembersContaining(new Member(currentUser.getId(), currentUser.getUsername()));
    }

    public Chat get(String id) {
        validateChatMembership(id, UserContextHolder.get().getId());
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Chat not found"));
    }

    public Chat create(String name) {
        Ulid id = getUlid();
        Instant now = now();
        UserContext owner = UserContextHolder.get();
        Chat toSave = new Chat(id.toString(), name, List.of(new Member(owner.getId(), owner.getUsername())), owner.getId(), now, now);

        return repository.save(toSave);
    }

    public InvitationResponse generateInvitation(String chatId) {
        validateChatOwnership(chatId, UserContextHolder.get().getId());
        return invitationService.generateInvitation(chatId);
    }

    public List<InvitationResponse> listInvitations(String chatId) {
        validateChatOwnership(chatId, UserContextHolder.get().getId());
        return invitationService.listActiveInvitations(chatId);
    }

    public Chat redeemInvitation(String code) {
        return invitationService.redeemInvitation(code);
    }

    public void delete(String chatId) {
        validateChatOwnership(chatId, UserContextHolder.get().getId());
        messageRepository.deleteByChatId(chatId);
        repository.deleteById(chatId);
    }

    public void validateChatMembership(String chatId, String requestedBy) {
        Chat chat = repository.findById(chatId).orElse(null);

        if (chat == null || !chat.members().stream().map(Member::id).toList().contains(requestedBy)) {
            throw new ForbiddenException(FORBIDDEN_ERROR);
        }
    }

    public void validateChatOwnership(String chatId, String requestedBy) {
        Chat chat = repository.findById(chatId).orElse(null);

        if (chat == null || !chat.createdBy().equals(requestedBy)) {
            throw new ForbiddenException(FORBIDDEN_ERROR);
        }
    }

}
