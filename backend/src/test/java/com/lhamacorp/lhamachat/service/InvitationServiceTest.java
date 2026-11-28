package com.lhamacorp.lhamachat.service;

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
import com.lhamacorp.lhamachat.service.invitation.InvitationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;

import java.util.List;
import java.util.Optional;

import static java.time.Instant.now;
import static java.util.Collections.emptyList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InvitationServiceTest {

    @Mock
    private InvitationRepository invitationRepository;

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

        Chat chat = new Chat(chatId, chatName, List.of(new Member(userId, "User")), userId, now(), now(), null);
        UserContext userContext = new UserContext(userId, "user123", emptyList());

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
            when(invitationRepository.existsByCode(any())).thenReturn(false);
            when(invitationRepository.save(any(Invitation.class))).thenAnswer(invocation -> {
                Invitation invitation = invocation.getArgument(0);
                return new Invitation(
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

        Chat chat = new Chat(chatId, chatName, List.of(new Member(ownerId, "Owner")), ownerId, now(), now(), null);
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

        Invitation invitation = new Invitation("inv-123", code, chatId, "owner-456", now(), InvitationStatus.ACTIVE, null);
        Chat chat = new Chat(chatId, chatName, List.of(new Member("owner-456", "Owner")), "owner-456", now(), now(), null);
        UserContext userContext = new UserContext(userId, "user123", emptyList());

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(invitationRepository.findByCode(code)).thenReturn(Optional.of(invitation));
            when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
            when(invitationRepository.claim(code, userId)).thenReturn(Optional.of(invitation));
            Chat joined = new Chat(chatId, chatName, List.of(new Member("owner-456", "Owner"), new Member(userId, "user123")), "owner-456", now(), now(), null);
            when(chatRepository.addMember(eq(chatId), eq(new Member(userId, "user123")), any())).thenReturn(Optional.of(joined));

            Chat result = invitationService.redeemInvitation(code);

            // then
            assertNotNull(result);
            assertEquals(chatName, result.name());
            assertTrue(result.members().stream().anyMatch(member -> member.id().equals(userId)));
            verify(chatRepository, never()).save(any());
            verify(invitationRepository, never()).save(any());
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

        Invitation usedInvitation = new Invitation("inv-123", code, "chat-123", "owner-456", now(), InvitationStatus.USED, "other-user");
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

    private static final String CODE = "ABC12345";
    private static final String CHAT_ID = "chat-123";
    private static final UserContext USER = new UserContext("user-123", "user123", emptyList());

    private void givenActiveInvitationForChat() {
        Invitation invitation = new Invitation("inv-123", CODE, CHAT_ID, "owner-456", now(), InvitationStatus.ACTIVE, null);
        Chat chat = new Chat(CHAT_ID, "Test Chat", List.of(new Member("owner-456", "Owner")), "owner-456", now(), now(), null);
        when(invitationRepository.findByCode(CODE)).thenReturn(Optional.of(invitation));
        when(chatRepository.findById(CHAT_ID)).thenReturn(Optional.of(chat));
    }

    @Test
    void testRedeemInvitationLosingTheClaimRaceIsBadRequest() {
        givenActiveInvitationForChat();
        when(invitationRepository.claim(CODE, USER.id())).thenReturn(Optional.empty());

        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(USER);
            assertThrows(BadRequestException.class, () -> invitationService.redeemInvitation(CODE));
        }

        verify(chatRepository, never()).addMember(any(), any(), any());
    }

    @Test
    void testRedeemInvitationWhenAlreadyJoinedConcurrentlyIsBadRequest() {
        givenActiveInvitationForChat();
        when(invitationRepository.claim(CODE, USER.id())).thenReturn(Optional.of(mock(Invitation.class)));
        when(chatRepository.addMember(eq(CHAT_ID), any(), any())).thenReturn(Optional.empty());
        when(chatRepository.existsById(CHAT_ID)).thenReturn(true);

        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(USER);
            assertThrows(BadRequestException.class, () -> invitationService.redeemInvitation(CODE));
        }
    }

    @Test
    void testRedeemInvitationWhenChatDeletedConcurrentlyIsNotFound() {
        givenActiveInvitationForChat();
        when(invitationRepository.claim(CODE, USER.id())).thenReturn(Optional.of(mock(Invitation.class)));
        when(chatRepository.addMember(eq(CHAT_ID), any(), any())).thenReturn(Optional.empty());
        when(chatRepository.existsById(CHAT_ID)).thenReturn(false);

        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(USER);
            assertThrows(NotFoundException.class, () -> invitationService.redeemInvitation(CODE));
        }
    }
}
