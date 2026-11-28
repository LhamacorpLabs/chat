package com.lhamacorp.lhamachat.service.invitation;

import com.github.f4b6a3.ulid.UlidCreator;
import com.lhamacorp.lhamachat.api.chat.dto.InvitationResponse;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.invitation.Invitation;
import com.lhamacorp.lhamachat.domain.invitation.InvitationStatus;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.exception.NotFoundException;
import com.lhamacorp.lhamachat.exception.UnauthorizedException;
import com.lhamacorp.lhamachat.repository.chat.ChatRepository;
import com.lhamacorp.lhamachat.repository.invitation.InvitationRepository;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

import static com.lhamacorp.lhamachat.domain.invitation.InvitationStatus.ACTIVE;
import static java.time.Instant.now;
import static java.time.temporal.ChronoUnit.DAYS;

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
    private static final String EVERY_DAY = "0 0 0 * * *";

    public InvitationResponse generateInvitation(String chatId) {
        String currentUserId = UserContextHolder.get().id();

        Chat chat = chatRepository.findById(chatId)
                .orElseThrow(() -> new NotFoundException("Chat not found"));

        if (!chat.createdBy().equals(currentUserId)) {
            throw new UnauthorizedException("Only chat owners can generate invitation codes");
        }

        String code = generateUniqueCode();

        Invitation invitation = new Invitation(
                UlidCreator.getUlid().toString(),
                code,
                chatId,
                currentUserId,
                now(),
                ACTIVE,
                null
        );

        Invitation saved = invitationRepository.save(invitation);

        return mapToResponse(saved, chat.name());
    }

    public List<InvitationResponse> listActiveInvitations(String chatId) {
        String currentUserId = UserContextHolder.get().id();

        Chat chat = chatRepository.findById(chatId)
                .orElseThrow(() -> new NotFoundException("Chat not found"));

        if (!chat.createdBy().equals(currentUserId)) {
            throw new UnauthorizedException("Only chat owners can view invitation codes");
        }

        List<Invitation> activeInvitations = invitationRepository
                .findByChatIdAndStatus(chatId, ACTIVE);

        return activeInvitations.stream()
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

        Chat chat = chatRepository.findById(invitation.chatId())
                .orElseThrow(() -> new NotFoundException("Chat no longer exists"));

        if (chat.members().stream().map(Member::id).toList().contains(currentMember.id())) {
            throw new BadRequestException("You are already a member of this chat");
        }

        List<Member> updatedMembers = new ArrayList<>(chat.members());
        updatedMembers.add(currentMember);

        Chat updatedChat = new Chat(
                chat.id(),
                chat.name(),
                updatedMembers,
                chat.createdBy(),
                chat.createdAt(),
                now(),
                chat.lastMessageAt()
        );

        Invitation usedInvitation = new Invitation(
                invitation.id(),
                invitation.code(),
                invitation.chatId(),
                invitation.createdBy(),
                invitation.createdAt(),
                InvitationStatus.USED,
                currentMember.id()
        );

        chatRepository.save(updatedChat);
        invitationRepository.save(usedInvitation);

        return updatedChat;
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
                .filter(inv -> inv.createdAt().isBefore(now().minus(1, DAYS)))
                .forEach(invitationRepository::delete);
    }

}