package com.lhamacorp.lhamachat.service.invitation;

import com.github.f4b6a3.ulid.UlidCreator;
import com.lhamacorp.lhamachat.api.chat.dto.InvitationResponse;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.invitation.Invitation;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.exception.NotFoundException;
import com.lhamacorp.lhamachat.repository.chat.ChatRepository;
import com.lhamacorp.lhamachat.repository.invitation.InvitationRepository;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;

import static com.lhamacorp.lhamachat.domain.invitation.InvitationStatus.ACTIVE;
import static java.time.Instant.now;

@Service
public class InvitationService {

    private final InvitationRepository invitationRepository;
    private final ChatRepository chatRepository;

    public InvitationService(InvitationRepository invitationRepository, ChatRepository chatRepository) {
        this.invitationRepository = invitationRepository;
        this.chatRepository = chatRepository;
    }

    private static final String CODE_CHARACTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom random = new SecureRandom();
    private static final int CODE_LENGTH = 8;
    private static final Duration LIFETIME = Duration.ofHours(24);
    private static final String EVERY_DAY = "0 0 0 * * *";

    // Callers check chat ownership (ChatService.validateChatOwnership).
    public InvitationResponse generateInvitation(Chat chat) {
        String code = generateUniqueCode();

        Invitation invitation = new Invitation(
                UlidCreator.getUlid().toString(),
                code,
                chat.id(),
                UserContextHolder.get().id(),
                now(),
                ACTIVE,
                null
        );

        Invitation saved = invitationRepository.save(invitation);

        return mapToResponse(saved, chat.name());
    }

    public List<InvitationResponse> listActiveInvitations(Chat chat) {
        return invitationRepository.findByChatIdAndStatus(chat.id(), ACTIVE).stream()
                .filter(invitation -> !isExpired(invitation))
                .map(invitation -> mapToResponse(invitation, chat.name()))
                .toList();
    }

    public Chat redeemInvitation(String code) {
        UserContext user = UserContextHolder.get();
        Member currentMember = new Member(user.id(), user.username());

        Invitation invitation = invitationRepository.findByCode(code)
                .orElseThrow(() -> new NotFoundException("Invalid invitation code"));

        if (invitation.status() != ACTIVE) {
            throw new BadRequestException("Invitation code has already been used");
        }

        if (isExpired(invitation)) {
            throw new BadRequestException("Invitation code has expired");
        }

        Chat chat = chatRepository.findById(invitation.chatId())
                .orElseThrow(() -> new NotFoundException("Chat no longer exists"));

        if (chat.members().stream().map(Member::id).toList().contains(currentMember.id())) {
            throw new BadRequestException("You are already a member of this chat");
        }

        invitationRepository.claim(code, currentMember.id())
                .orElseThrow(() -> new BadRequestException("Invitation code has already been used"));

        return chatRepository.addMember(chat.id(), currentMember, now())
                .orElseThrow(() -> chatRepository.existsById(chat.id())
                        ? new BadRequestException("You are already a member of this chat")
                        : new NotFoundException("Chat no longer exists"));
    }

    public void deleteForChat(String chatId) {
        invitationRepository.deleteByChatId(chatId);
    }

    private boolean isExpired(Invitation invitation) {
        return invitation.createdAt().isBefore(now().minus(LIFETIME));
    }

    private String generateUniqueCode() {
        String code;
        int attempts = 0;
        final int maxAttempts = 100;

        do {
            code = generateRandomCode();
            attempts++;

            if (attempts > maxAttempts) {
                throw new BadRequestException("Unable to generate unique invitation code");
            }
        } while (invitationRepository.existsByCode(code));

        return code;
    }

    private String generateRandomCode() {
        StringBuilder code = new StringBuilder(CODE_LENGTH);

        for (int i = 0; i < CODE_LENGTH; i++) {
            int index = random.nextInt(CODE_CHARACTERS.length());
            code.append(CODE_CHARACTERS.charAt(index));
        }

        return code.toString();
    }

    private InvitationResponse mapToResponse(Invitation invitation, String chatName) {
        return new InvitationResponse(
                invitation.id(),
                invitation.code(),
                invitation.chatId(),
                chatName,
                invitation.createdAt(),
                invitation.status(),
                invitation.createdBy(),
                invitation.usedBy()
        );
    }

    @Scheduled(cron = EVERY_DAY)
    @SchedulerLock(name = "InvitationService_cleanupOldInvitations")
    public void cleanupInvitations() {
        invitationRepository.findAll().stream()
                .filter(this::isExpired)
                .forEach(invitationRepository::delete);
    }

}