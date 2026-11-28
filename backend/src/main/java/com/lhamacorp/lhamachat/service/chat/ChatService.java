package com.lhamacorp.lhamachat.service.chat;

import com.github.f4b6a3.ulid.Ulid;
import com.lhamacorp.lhamachat.api.chat.dto.InvitationResponse;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.exception.ForbiddenException;
import com.lhamacorp.lhamachat.repository.chat.ChatRepository;
import com.lhamacorp.lhamachat.repository.message.MessageRepository;
import com.lhamacorp.lhamachat.service.invitation.InvitationService;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

import static com.github.f4b6a3.ulid.UlidCreator.getUlid;
import static java.time.Instant.now;

@Service
public class ChatService {

    private final ChatRepository repository;
    private final MessageRepository messageRepository;
    private final InvitationService invitationService;

    public ChatService(ChatRepository repository, MessageRepository messageRepository, InvitationService invitationService) {
        this.repository = repository;
        this.messageRepository = messageRepository;
        this.invitationService = invitationService;
    }

    private static final String FORBIDDEN_ERROR = "You cannot execute this operation";
    private static final int MAX_NAME_LENGTH = 100;

    public List<Chat> get() {
        UserContext currentUser = UserContextHolder.get();
        return repository.findByMembersContaining(new Member(currentUser.id(), currentUser.username()));
    }

    public Chat get(String id) {
        return validateChatMembership(id, UserContextHolder.get().id());
    }

    public Chat create(String name) {
        if (name == null || name.isBlank()) {
            throw new BadRequestException("Chat name must not be empty");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new BadRequestException("Chat name must be at most " + MAX_NAME_LENGTH + " characters");
        }

        Ulid id = getUlid();
        Instant now = now();
        UserContext owner = UserContextHolder.get();
        Chat toSave = new Chat(id.toString(), name, List.of(new Member(owner.id(), owner.username())), owner.id(), now, now, null);

        return repository.save(toSave);
    }

    public Chat getMetadata(String id) {
        return get(id);
    }

    public void updateLastMessage(String id, Instant date) {
        repository.updateLastMessageAt(id, date);
    }

    public List<Member> getMembers(String id) {
        Chat chat = validateChatMembership(id, UserContextHolder.get().id());
        return chat.members();
    }

    public Chat removeMemberOrLeave(String id, String memberId) {
        Chat chat = validateChatMembership(id, UserContextHolder.get().id());
        String currentUserId = UserContextHolder.get().id();

        if (memberId.equals(chat.createdBy())) {
            throw new BadRequestException("Chat owner cannot be removed");
        }

        if (!memberId.equals(currentUserId) && !currentUserId.equals(chat.createdBy())) {
            throw new ForbiddenException(FORBIDDEN_ERROR);
        }

        chat.members().removeIf(member -> member.id().equals(memberId));
        return repository.save(chat);
    }

    public InvitationResponse generateInvitation(String chatId) {
        validateChatOwnership(chatId, UserContextHolder.get().id());
        return invitationService.generateInvitation(chatId);
    }

    public List<InvitationResponse> listInvitations(String chatId) {
        validateChatOwnership(chatId, UserContextHolder.get().id());
        return invitationService.listActiveInvitations(chatId);
    }

    public Chat redeemInvitation(String code) {
        return invitationService.redeemInvitation(code);
    }

    public void delete(String chatId) {
        validateChatOwnership(chatId, UserContextHolder.get().id());
        messageRepository.deleteByChatId(chatId);
        repository.deleteById(chatId);
    }

    public Chat validateChatMembership(String chatId, String requestedBy) {
        Chat chat = repository.findById(chatId).orElse(null);

        if (chat == null || !chat.members().stream().map(Member::id).toList().contains(requestedBy)) {
            throw new ForbiddenException(FORBIDDEN_ERROR);
        }

        return chat;
    }

    public Chat validateChatOwnership(String chatId, String requestedBy) {
        Chat chat = repository.findById(chatId).orElse(null);

        if (chat == null || !chat.createdBy().equals(requestedBy)) {
            throw new ForbiddenException(FORBIDDEN_ERROR);
        }

        return chat;
    }

}
