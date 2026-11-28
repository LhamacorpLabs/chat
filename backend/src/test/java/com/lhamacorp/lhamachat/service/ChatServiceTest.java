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
import com.lhamacorp.lhamachat.domain.message.Message;
import com.lhamacorp.lhamachat.repository.image.ImageRepository;
import com.lhamacorp.lhamachat.repository.message.FavoriteMessageRepository;
import com.lhamacorp.lhamachat.repository.message.MessageRepository;
import com.lhamacorp.lhamachat.repository.message.ReactMessageRepository;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import com.lhamacorp.lhamachat.service.invitation.InvitationService;
import com.lhamacorp.lhamachat.service.message.EncryptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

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

    @Mock
    private ReactMessageRepository reactRepository;

    @Mock
    private FavoriteMessageRepository favoriteRepository;

    @Mock
    private ImageRepository imageRepository;

    @Mock
    private EncryptionService encryptionService;

    private ChatService chatService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        chatService = new ChatService(chatRepository, messageRepository, invitationService,
                reactRepository, favoriteRepository, imageRepository, encryptionService);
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
            when(invitationService.generateInvitation(chat)).thenReturn(expectedResponse);

            InvitationResponse result = chatService.generateInvitation(chatId);

            // then
            assertEquals(expectedResponse, result);
            verify(invitationService).generateInvitation(chat);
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
            when(messageRepository.streamByChatId(chatId)).thenReturn(Stream.empty());

            chatService.delete(chatId);

            // then
            verify(messageRepository).deleteByChatId(chatId);
            verify(chatRepository).deleteById(chatId);
            verify(imageRepository, never()).deleteAllById(any());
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
            when(chatRepository.removeMember(eq(chatId), eq(memberToRemoveId), any()))
                    .thenReturn(Optional.of(new Chat(chatId, "Test Chat", List.of(owner, member), ownerId, Instant.now(), Instant.now(), null)));

            Chat result = chatService.removeMemberOrLeave(chatId, memberToRemoveId);

            // then
            assertEquals(2, result.members().size());
            assertFalse(result.members().stream().anyMatch(m -> m.id().equals(memberToRemoveId)));
            assertTrue(result.members().stream().anyMatch(m -> m.id().equals(ownerId)));
            assertTrue(result.members().stream().anyMatch(m -> m.id().equals(memberId)));

            verify(chatRepository).findById(chatId);
            verify(chatRepository).removeMember(eq(chatId), eq(memberToRemoveId), any());
            verify(chatRepository, never()).save(any(Chat.class));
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
            when(chatRepository.removeMember(eq(chatId), eq(memberId), any()))
                    .thenReturn(Optional.of(new Chat(chatId, "Test Chat", List.of(owner), ownerId, Instant.now(), Instant.now(), null)));

            Chat result = chatService.removeMemberOrLeave(chatId, memberId);

            // then
            assertEquals(1, result.members().size());
            assertFalse(result.members().stream().anyMatch(m -> m.id().equals(memberId)));
            assertTrue(result.members().stream().anyMatch(m -> m.id().equals(ownerId)));

            verify(chatRepository).findById(chatId);
            verify(chatRepository).removeMember(eq(chatId), eq(memberId), any());
            verify(chatRepository, never()).save(any(Chat.class));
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

    @Test
    void testDeleteChatRemovesEverythingThatBelongsToIt() {
        String chatId = "chat-123";
        String ownerId = "owner-1";
        Chat chat = new Chat(chatId, "Test Chat", List.of(new Member(ownerId, "owner")), ownerId, Instant.now(), Instant.now(), null);

        Message withImages = new Message("m1", chatId, ownerId, "enc1", Instant.now());
        Message withReplyAndImage = new Message("m2", chatId, ownerId, "enc2", Instant.now());
        Message unreadable = new Message("m3", chatId, ownerId, "corrupt", Instant.now());
        when(encryptionService.decryptMessage("enc1", chatId)).thenReturn("look\nimage:img-1\nimage:img-2");
        when(encryptionService.decryptMessage("enc2", chatId)).thenReturn("reply:m1\nnice\n  image:img-3  ");
        when(encryptionService.decryptMessage("corrupt", chatId)).thenThrow(new RuntimeException("bad tag"));

        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(new UserContext(ownerId, "owner", emptyList()));
            when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));
            when(messageRepository.streamByChatId(chatId)).thenReturn(Stream.of(withImages, unreadable, withReplyAndImage));

            chatService.delete(chatId);
        }

        verify(reactRepository).deleteByChatId(chatId);
        verify(favoriteRepository).deleteByChatId(chatId);
        verify(invitationService).deleteForChat(chatId);
        verify(imageRepository).deleteAllById(Set.of("img-1", "img-2", "img-3"));

        // The chat goes last, so a failed delete can be retried by the owner.
        InOrder order = inOrder(messageRepository, chatRepository);
        order.verify(messageRepository).deleteByChatId(chatId);
        order.verify(chatRepository).deleteById(chatId);
    }

    @Test
    void testDeleteChatByNonOwnerDeletesNothing() {
        String chatId = "chat-123";
        Chat chat = new Chat(chatId, "Test Chat", List.of(new Member("owner-1", "owner"), new Member("member-1", "member")), "owner-1", Instant.now(), Instant.now(), null);

        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(new UserContext("member-1", "member", emptyList()));
            when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

            assertThrows(ForbiddenException.class, () -> chatService.delete(chatId));
        }

        verifyNoInteractions(reactRepository, favoriteRepository, imageRepository, encryptionService, invitationService);
        verify(messageRepository, never()).deleteByChatId(any());
        verify(chatRepository, never()).deleteById(any());
    }

    @Test
    void testNonOwnerCannotCreateOrListInvitations() {
        String chatId = "chat-123";
        Chat chat = new Chat(chatId, "Test Chat", List.of(new Member("owner-1", "owner"), new Member("member-1", "member")), "owner-1", Instant.now(), Instant.now(), null);

        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(new UserContext("member-1", "member", emptyList()));
            when(chatRepository.findById(chatId)).thenReturn(Optional.of(chat));

            assertThrows(ForbiddenException.class, () -> chatService.generateInvitation(chatId));
            assertThrows(ForbiddenException.class, () -> chatService.listInvitations(chatId));
        }

        verifyNoInteractions(invitationService);
    }
}
