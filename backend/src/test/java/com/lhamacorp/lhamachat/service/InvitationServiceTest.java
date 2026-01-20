package com.lhamacorp.lhamachat.service;

import com.lhamacorp.lhamachat.api.dto.InvitationResponse;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.Chat;
import com.lhamacorp.lhamachat.domain.InvitationCode;
import com.lhamacorp.lhamachat.domain.InvitationStatus;
import com.lhamacorp.lhamachat.domain.Member;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.exception.NotFoundException;
import com.lhamacorp.lhamachat.exception.UnauthorizedException;
import com.lhamacorp.lhamachat.repository.ChatRepository;
import com.lhamacorp.lhamachat.repository.InvitationCodeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static java.util.Collections.emptyList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InvitationServiceTest {

    @Mock
    private InvitationCodeRepository invitationRepository;

    @Mock
    private ChatRepository chatRepository;

    private InvitationService invitationService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        invitationService = new InvitationService(invitationRepository, chatRepository);
    }

    @Test
    void testGenerateInvitation() {
        // given
        String chatId = "chat-123";
        String userId = "user-123";
        String chatName = "Test Chat";
        String generatedCode = "ABC12345";

        Chat chat = new Chat(chatId, chatName, List.of(new Member(userId, "User")), userId, Instant.now(), Instant.now());
        UserContext userContext = new UserContext(userId, "user123", emptyList());

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
            when(invitationRepository.existsByCode(any())).thenReturn(false);
            when(invitationRepository.save(any(InvitationCode.class))).thenAnswer(invocation -> {
                InvitationCode invitation = invocation.getArgument(0);
                return new InvitationCode(
                        "inv-123",
                        generatedCode,
                        invitation.chatId(),
                        invitation.createdBy(),
                        invitation.createdAt(),
                        invitation.status(),
                        invitation.usedBy()
                );
            });

            InvitationResponse result = invitationService.generateInvitation(chatId);

            // then
            assertNotNull(result);
            assertEquals(generatedCode, result.code());
            assertEquals(chatId, result.chatId());
            assertEquals(chatName, result.chatName());
        }
    }

    @Test
    void testGenerateInvitationThrowsNotFoundWhenChatDoesNotExist() {
        // given
        String chatId = "nonexistent-chat";
        String userId = "user-123";
        UserContext userContext = new UserContext(userId, "user123", emptyList());

        // when & then
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(chatRepository.findById(chatId)).thenReturn(Optional.empty());

            assertThrows(NotFoundException.class, () -> {
                invitationService.generateInvitation(chatId);
            });
        }
    }

    @Test
    void testGenerateInvitationThrowsUnauthorizedWhenNotOwner() {
        // given
        String chatId = "chat-123";
        String userId = "user-123";
        String ownerId = "owner-456";
        String chatName = "Test Chat";

        Chat chat = new Chat(chatId, chatName, List.of(new Member(ownerId, "Owner")), ownerId, Instant.now(), Instant.now());
        UserContext userContext = new UserContext(userId, "user123", emptyList());

        // when & then
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

            assertThrows(UnauthorizedException.class, () -> {
                invitationService.generateInvitation(chatId);
            });
        }
    }

    @Test
    void testRedeemInvitation() {
        // given
        String code = "ABC12345";
        String chatId = "chat-123";
        String userId = "user-123";
        String chatName = "Test Chat";

        InvitationCode invitation = new InvitationCode("inv-123", code, chatId, "owner-456", Instant.now(), InvitationStatus.ACTIVE, null);
        Chat chat = new Chat(chatId, chatName, List.of(new Member("owner-456", "Owner")), "owner-456", Instant.now(), Instant.now());
        UserContext userContext = new UserContext(userId, "user123", emptyList());

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(invitationRepository.findByCode(code)).thenReturn(Optional.of(invitation));
            when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
            when(chatRepository.save(any(Chat.class))).thenAnswer(invocation -> invocation.getArgument(0));
            when(invitationRepository.save(any(InvitationCode.class))).thenAnswer(invocation -> invocation.getArgument(0));

            Chat result = invitationService.redeemInvitation(code);

            // then
            assertNotNull(result);
            assertEquals(chatName, result.name());
            assertTrue(result.members().stream().anyMatch(member -> member.id().equals(userId)));
        }
    }

    @Test
    void testRedeemInvitationThrowsNotFoundForInvalidCode() {
        // given
        String code = "INVALID";
        String userId = "user-123";
        UserContext userContext = new UserContext(userId, "user123", emptyList());

        // when & then
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(invitationRepository.findByCode(code)).thenReturn(Optional.empty());

            assertThrows(NotFoundException.class, () -> {
                invitationService.redeemInvitation(code);
            });
        }
    }

    @Test
    void testRedeemInvitationThrowsBadRequestForUsedCode() {
        // given
        String code = "ABC12345";
        String userId = "user-123";

        InvitationCode usedInvitation = new InvitationCode("inv-123", code, "chat-123", "owner-456", Instant.now(), InvitationStatus.USED, "other-user");
        UserContext userContext = new UserContext(userId, "user123", emptyList());

        // when & then
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(invitationRepository.findByCode(code)).thenReturn(Optional.of(usedInvitation));

            assertThrows(BadRequestException.class, () -> {
                invitationService.redeemInvitation(code);
            });
        }
    }
}