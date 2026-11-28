package com.lhamacorp.lhamachat.service;

import com.lhamacorp.lhamachat.api.chat.dto.InvitationResponse;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.invitation.InvitationStatus;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.exception.ForbiddenException;
import com.lhamacorp.lhamachat.repository.chat.ChatRepository;
import com.lhamacorp.lhamachat.repository.message.MessageRepository;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import com.lhamacorp.lhamachat.service.invitation.InvitationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static java.util.Collections.emptyList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ChatServiceTest {

    @Mock
    private ChatRepository chatRepository;

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private InvitationService invitationService;

    private ChatService chatService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        chatService = new ChatService(chatRepository, messageRepository, invitationService);
    }

    @Test
    void testGetChatsForUser() {
        // given
        String userId = "user-123";
        String username = "user123";
        Member member = new Member(userId, username);
        UserContext userContext = new UserContext(userId, username, emptyList());

        List<Chat> expectedChats = List.of(
                new Chat("chat-1", "Chat 1", List.of(member), userId, Instant.now(), Instant.now(), null)
        );

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(chatRepository.findByMembersContaining(member)).thenReturn(expectedChats);

            List<Chat> result = chatService.get();

            // then
            assertEquals(expectedChats, result);
            verify(chatRepository).findByMembersContaining(member);
        }
    }

    @Test
    void testGetChatById() {
        // given
        String chatId = "chat-123";
        String userId = "user-123";
        String username = "user123";
        Member member = new Member(userId, username);
        UserContext userContext = new UserContext(userId, username, emptyList());

        Chat expectedChat = new Chat(chatId, "Test Chat", List.of(member), userId, Instant.now(), Instant.now(), null);

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(chatRepository.findById(chatId)).thenReturn(Optional.of(expectedChat));

            Chat result = chatService.get(chatId);

            // then
            assertEquals(expectedChat, result);
        }
    }

    @Test
    void testCreateChat() {
        // given
        String chatName = "New Chat";
        String userId = "user-123";
        String username = "user123";
        UserContext userContext = new UserContext(userId, username, emptyList());

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(chatRepository.save(any(Chat.class))).thenAnswer(invocation -> invocation.getArgument(0));

            Chat result = chatService.create(chatName);

            // then
            assertNotNull(result);
            assertEquals(chatName, result.name());
            assertEquals(userId, result.createdBy());
            assertEquals(1, result.members().size());
            assertEquals(userId, result.members().get(0).id());
            assertEquals(username, result.members().get(0).name());

            verify(chatRepository).save(any(Chat.class));
        }
    }

    @Test
    void testGenerateInvitation() {
        // given
        String chatId = "chat-123";
        String userId = "user-123";
        String username = "user123";
        Member member = new Member(userId, username);
        UserContext userContext = new UserContext(userId, username, emptyList());

        Chat chat = new Chat(chatId, "Test Chat", List.of(member), userId, Instant.now(), Instant.now(), null);
        InvitationResponse expectedResponse = new InvitationResponse("inv-123", "ABC12345", chatId, "Test Chat", Instant.now(), InvitationStatus.ACTIVE, userId, null);

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
            when(invitationService.generateInvitation(chatId)).thenReturn(expectedResponse);

            InvitationResponse result = chatService.generateInvitation(chatId);

            // then
            assertEquals(expectedResponse, result);
            verify(invitationService).generateInvitation(chatId);
        }
    }

    @Test
    void testDeleteChat() {
        // given
        String chatId = "chat-123";
        String userId = "user-123";
        String username = "user123";
        Member member = new Member(userId, username);
        UserContext userContext = new UserContext(userId, username, emptyList());

        Chat chat = new Chat(chatId, "Test Chat", List.of(member), userId, Instant.now(), Instant.now(), null);

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

            chatService.delete(chatId);

            // then
            verify(messageRepository).deleteByChatId(chatId);
            verify(chatRepository).deleteById(chatId);
        }
    }

    @Test
    void testValidateChatMembershipThrowsForbiddenWhenNotMember() {
        // given
        String chatId = "chat-123";
        String userId = "user-123";
        String otherUserId = "other-user";
        Member member = new Member(otherUserId, "other");

        Chat chat = new Chat(chatId, "Test Chat", List.of(member), otherUserId, Instant.now(), Instant.now(), null);
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

        // when & then
        assertThrows(ForbiddenException.class, () -> {
            chatService.validateChatMembership(chatId, userId);
        });
    }

    @Test
    void testValidateChatOwnershipThrowsForbiddenWhenNotOwner() {
        // given
        String chatId = "chat-123";
        String userId = "user-123";
        String ownerId = "owner-456";
        Member member = new Member(ownerId, "owner");

        Chat chat = new Chat(chatId, "Test Chat", List.of(member), ownerId, Instant.now(), Instant.now(), null);
        when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

        // when & then
        assertThrows(ForbiddenException.class, () -> {
            chatService.validateChatOwnership(chatId, userId);
        });
    }

    @Test
    void testOwnerCanRemoveOtherMembers() {
        // given
        String chatId = "chat-123";
        String ownerId = "owner-456";
        String memberId = "member-789";
        String memberToRemoveId = "remove-me-123";

        Member owner = new Member(ownerId, "owner");
        Member member = new Member(memberId, "member");
        Member memberToRemove = new Member(memberToRemoveId, "removeMe");

        List<Member> members = new ArrayList<>(List.of(owner, member, memberToRemove));
        Chat chat = new Chat(chatId, "Test Chat", members, ownerId, Instant.now(), Instant.now(), null);

        UserContext ownerContext = new UserContext(ownerId, "owner", emptyList());

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(ownerContext);

            when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
            when(chatRepository.save(any(Chat.class))).thenAnswer(invocation -> invocation.getArgument(0));

            Chat result = chatService.removeMemberOrLeave(chatId, memberToRemoveId);

            // then
            assertEquals(2, result.members().size());
            assertFalse(result.members().stream().anyMatch(m -> m.id().equals(memberToRemoveId)));
            assertTrue(result.members().stream().anyMatch(m -> m.id().equals(ownerId)));
            assertTrue(result.members().stream().anyMatch(m -> m.id().equals(memberId)));

            verify(chatRepository).findById(chatId);
            verify(chatRepository).save(any(Chat.class));
        }
    }

    @Test
    void testNonOwnerCanRemoveThemselves() {
        // given
        String chatId = "chat-123";
        String ownerId = "owner-456";
        String memberId = "member-789";

        Member owner = new Member(ownerId, "owner");
        Member member = new Member(memberId, "member");

        List<Member> members = new ArrayList<>(List.of(owner, member));
        Chat chat = new Chat(chatId, "Test Chat", members, ownerId, Instant.now(), Instant.now(), null);

        UserContext memberContext = new UserContext(memberId, "member", emptyList());

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(memberContext);

            when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
            when(chatRepository.save(any(Chat.class))).thenAnswer(invocation -> invocation.getArgument(0));

            Chat result = chatService.removeMemberOrLeave(chatId, memberId);

            // then
            assertEquals(1, result.members().size());
            assertFalse(result.members().stream().anyMatch(m -> m.id().equals(memberId)));
            assertTrue(result.members().stream().anyMatch(m -> m.id().equals(ownerId)));

            verify(chatRepository).findById(chatId);
            verify(chatRepository).save(any(Chat.class));
        }
    }

    @Test
    void testNonOwnerCannotRemoveOtherMembers() {
        // given
        String chatId = "chat-123";
        String ownerId = "owner-456";
        String memberId = "member-789";
        String otherMemberId = "other-member-101";

        Member owner = new Member(ownerId, "owner");
        Member member = new Member(memberId, "member");
        Member otherMember = new Member(otherMemberId, "otherMember");

        List<Member> members = new ArrayList<>(List.of(owner, member, otherMember));
        Chat chat = new Chat(chatId, "Test Chat", members, ownerId, Instant.now(), Instant.now(), null);

        UserContext memberContext = new UserContext(memberId, "member", emptyList());

        // when & then
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(memberContext);

            when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

            assertThrows(ForbiddenException.class, () -> {
                chatService.removeMemberOrLeave(chatId, otherMemberId);
            });

            verify(chatRepository).findById(chatId);
            verify(chatRepository, never()).save(any(Chat.class));
        }
    }

    @Test
    void testCannotRemoveChatOwner() {
        // given
        String chatId = "chat-123";
        String ownerId = "owner-456";
        String memberId = "member-789";

        Member owner = new Member(ownerId, "owner");
        Member member = new Member(memberId, "member");

        List<Member> members = new ArrayList<>(List.of(owner, member));
        Chat chat = new Chat(chatId, "Test Chat", members, ownerId, Instant.now(), Instant.now(), null);

        UserContext memberContext = new UserContext(memberId, "member", emptyList());

        // when & then - Non-owner trying to remove owner
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(memberContext);

            when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

            assertThrows(BadRequestException.class, () -> {
                chatService.removeMemberOrLeave(chatId, ownerId);
            });

            verify(chatRepository).findById(chatId);
            verify(chatRepository, never()).save(any(Chat.class));
        }
    }

    @Test
    void testOwnerCannotRemoveThemselves() {
        // given
        String chatId = "chat-123";
        String ownerId = "owner-456";

        Member owner = new Member(ownerId, "owner");

        List<Member> members = new ArrayList<>(List.of(owner));
        Chat chat = new Chat(chatId, "Test Chat", members, ownerId, Instant.now(), Instant.now(), null);

        UserContext ownerContext = new UserContext(ownerId, "owner", emptyList());

        // when & then - Owner trying to remove themselves
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(ownerContext);

            when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

            assertThrows(BadRequestException.class, () -> {
                chatService.removeMemberOrLeave(chatId, ownerId);
            });

            verify(chatRepository).findById(chatId);
            verify(chatRepository, never()).save(any(Chat.class));
        }
    }

    @Test
    void testCreateRejectsMissingOrTooLongName() {
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(new UserContext("user-1", "user", emptyList()));

            assertThrows(BadRequestException.class, () -> chatService.create(null));
            assertThrows(BadRequestException.class, () -> chatService.create("  "));
            assertThrows(BadRequestException.class, () -> chatService.create("x".repeat(101)));
            verify(chatRepository, never()).save(any());
        }
    }
}
