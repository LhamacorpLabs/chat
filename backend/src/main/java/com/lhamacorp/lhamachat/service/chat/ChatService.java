package com.lhamacorp.lhamachat.service.chat;

import com.github.f4b6a3.ulid.Ulid;
import com.lhamacorp.lhamachat.api.chat.dto.InvitationResponse;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.domain.message.Message;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.exception.ForbiddenException;
import com.lhamacorp.lhamachat.exception.NotFoundException;
import com.lhamacorp.lhamachat.repository.chat.ChatRepository;
import com.lhamacorp.lhamachat.repository.image.ImageRepository;
import com.lhamacorp.lhamachat.repository.message.FavoriteMessageRepository;
import com.lhamacorp.lhamachat.repository.message.MessageRepository;
import com.lhamacorp.lhamachat.repository.message.ReactMessageRepository;
import com.lhamacorp.lhamachat.service.invitation.InvitationService;
import com.lhamacorp.lhamachat.service.message.EncryptionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static com.github.f4b6a3.ulid.UlidCreator.getUlid;
import static java.time.Instant.now;

@Service
public class ChatService {

    private final ChatRepository repository;
    private final MessageRepository messageRepository;
    private final InvitationService invitationService;
    private final ReactMessageRepository reactRepository;
    private final FavoriteMessageRepository favoriteRepository;
    private final ImageRepository imageRepository;
    private final EncryptionService encryptionService;

    public ChatService(ChatRepository repository,
                       MessageRepository messageRepository,
                       InvitationService invitationService,
                       ReactMessageRepository reactRepository,
                       FavoriteMessageRepository favoriteRepository,
                       ImageRepository imageRepository,
                       EncryptionService encryptionService) {
        this.repository = repository;
        this.messageRepository = messageRepository;
        this.invitationService = invitationService;
        this.reactRepository = reactRepository;
        this.favoriteRepository = favoriteRepository;
        this.imageRepository = imageRepository;
        this.encryptionService = encryptionService;
    }

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);
    private static final String FORBIDDEN_ERROR = "You cannot execute this operation";
    private static final String IMAGE_PREFIX = "image:";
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

        return repository.removeMember(id, memberId, now())
                .orElseThrow(() -> new NotFoundException("Chat not found"));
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

    // The chat is deleted last, so a delete that fails part-way can be retried by the owner.
    public void delete(String chatId) {
        validateChatOwnership(chatId, UserContextHolder.get().id());

        Set<String> imageIds = findImageIds(chatId);
        reactRepository.deleteByChatId(chatId);
        favoriteRepository.deleteByChatId(chatId);
        invitationService.deleteForChat(chatId);
        if (!imageIds.isEmpty()) {
            imageRepository.deleteAllById(imageIds);
        }
        messageRepository.deleteByChatId(chatId);
        repository.deleteById(chatId);
    }

    // Images aren't linked to a chat; they are referenced as "image:<id>" lines in messages.
    private Set<String> findImageIds(String chatId) {
        Set<String> imageIds = new HashSet<>();
        try (Stream<Message> messages = messageRepository.streamByChatId(chatId)) {
            messages.forEach(message -> {
                String content;
                try {
                    content = encryptionService.decryptMessage(message.message(), chatId);
                } catch (RuntimeException e) {
                    log.warn("Could not decrypt message {} while deleting chat {}", message.id(), chatId);
                    return;
                }
                content.lines()
                        .map(String::trim)
                        .filter(line -> line.startsWith(IMAGE_PREFIX))
                        .map(line -> line.substring(IMAGE_PREFIX.length()).trim())
                        .filter(id -> !id.isEmpty())
                        .forEach(imageIds::add);
            });
        }
        return imageIds;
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
