package com.lhamacorp.lhamachat.service;

import com.lhamacorp.lhamachat.api.message.dto.MessageResponse;
import com.lhamacorp.lhamachat.api.message.dto.PagedMessageResponse;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.domain.message.Message;
import com.lhamacorp.lhamachat.repository.message.MessageRepository;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import com.lhamacorp.lhamachat.service.image.ImageService;
import com.lhamacorp.lhamachat.service.message.MessageDecryptionService;
import com.lhamacorp.lhamachat.service.message.MessageService;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.exception.NotFoundException;
import com.github.f4b6a3.ulid.UlidCreator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static java.util.Collections.emptyList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MessageServiceTest {

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private ChatService chatService;

    @Mock
    private MessageDecryptionService messageDecryptionService;

    @Mock
    private ImageService imageService;

    private MessageService messageService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        messageService = new MessageService(messageRepository, chatService, messageDecryptionService, imageService);
    }

    @Test
    void testGetMessages() {
        // given
        String chatId = "chat-123";
        String userId = "user-123";
        int limit = 10;
        UserContext userContext = new UserContext(userId, "user123", emptyList());

        Member member = new Member(userId, "user123");
        Chat chat = new Chat(chatId, "Test Chat", List.of(member), userId, Instant.now(), Instant.now(), Instant.now());

        Message message1 = new Message("msg-1", chatId, userId, "encrypted1", Instant.now());
        Message message2 = new Message("msg-2", chatId, userId, "encrypted2", Instant.now());
        List<Message> messages = List.of(message1, message2);

        Pageable pageable = PageRequest.of(0, limit + 1);

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(chatService.validateChatMembership(chatId, userId)).thenReturn(chat);
            when(messageRepository.findByChatIdOrderByIdDesc(chatId, pageable)).thenReturn(messages);
            when(messageDecryptionService.getDecryptedMessage(message1, chatId)).thenReturn("decrypted1");
            when(messageDecryptionService.getDecryptedMessage(message2, chatId)).thenReturn("decrypted2");

            PagedMessageResponse result = messageService.get(chatId, limit, null, null);

            // then
            assertNotNull(result);
            assertEquals(2, result.messages().size());
            assertEquals("decrypted1", result.messages().get(0).message());
            assertEquals("user123", result.messages().get(0).username());
            assertEquals("decrypted2", result.messages().get(1).message());
            assertEquals("user123", result.messages().get(1).username());
            assertFalse(result.hasMore());
            assertNotNull(result.nextCursor());
            assertNotNull(result.prevCursor());

            verify(chatService).validateChatMembership(chatId, userId);
        }
    }

    @Test
    void testGetMessagesWithAfterCursor() {
        // given
        String chatId = "chat-123";
        String userId = "user-123";
        Instant afterTimestamp = Instant.parse("2024-01-01T10:00:00Z");
        String after = afterTimestamp.toString();
        int limit = 10;
        UserContext userContext = new UserContext(userId, "user123", emptyList());

        Member member = new Member(userId, "user123");
        Chat chat = new Chat(chatId, "Test Chat", List.of(member), userId, Instant.now(), Instant.now(), Instant.now());

        Message message1 = new Message("msg-1", chatId, userId, "encrypted1", Instant.now());
        List<Message> messages = List.of(message1);

        Pageable pageable = PageRequest.of(0, limit + 1);

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(chatService.validateChatMembership(chatId, userId)).thenReturn(chat);
            when(messageRepository.findByChatIdAndCreatedAtGreaterThanOrderByCreatedAtAscIdAsc(chatId, afterTimestamp, pageable)).thenReturn(messages);
            when(messageDecryptionService.getDecryptedMessage(message1, chatId)).thenReturn("decrypted1");

            PagedMessageResponse result = messageService.get(chatId, limit, null, after);

            // then
            assertNotNull(result);
            assertEquals(1, result.messages().size());
            assertEquals("decrypted1", result.messages().getFirst().message());
            assertEquals("user123", result.messages().getFirst().username());
            assertFalse(result.hasMore());

            verify(chatService).validateChatMembership(chatId, userId);
        }
    }

    @Test
    void testSaveMessage() {
        // given
        String chatId = "chat-123";
        String userId = "user-123";
        String messageText = "Hello World";
        String encryptedMessage = "encrypted-hello";
        UserContext userContext = new UserContext(userId, "user123", emptyList());

        Member member = new Member(userId, "user123");
        Chat chat = new Chat(chatId, "Test Chat", List.of(member), userId, Instant.now(), Instant.now(), Instant.now());

        Message savedMessage = new Message("msg-123", chatId, userId, encryptedMessage, Instant.now());

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(chatService.validateChatMembership(chatId, userId)).thenReturn(chat);
            when(messageDecryptionService.encryptMessage(messageText, chatId)).thenReturn(encryptedMessage);
            when(messageRepository.save(any(Message.class))).thenReturn(savedMessage);

            MessageResponse result = messageService.save(chatId, messageText);

            // then
            assertNotNull(result);
            assertEquals("msg-123", result.id());
            assertEquals(chatId, result.chatId());
            assertEquals(userId, result.userId());
            assertEquals("user123", result.username());
            assertEquals(messageText, result.message());

            verify(chatService).validateChatMembership(chatId, userId);
            verify(chatService).updateLastMessage(eq(chatId), any(Instant.class));
            verify(messageDecryptionService).encryptMessage(messageText, chatId);
            verify(messageRepository).save(any(Message.class));
        }
    }

    @Test
    void testGetMessagesLimitsToMaximum() {
        // given
        String chatId = "chat-123";
        String userId = "user-123";
        int limit = 200;
        UserContext userContext = new UserContext(userId, "user123", emptyList());

        Member member = new Member(userId, "user123");
        Chat chat = new Chat(chatId, "Test Chat", List.of(member), userId, Instant.now(), Instant.now(), Instant.now());

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(chatService.validateChatMembership(chatId, userId)).thenReturn(chat);
            when(messageRepository.findByChatIdOrderByIdDesc(eq(chatId), any(Pageable.class))).thenReturn(List.of());

            messageService.get(chatId, limit, null, null);

            // then
            verify(messageRepository).findByChatIdOrderByIdDesc(eq(chatId), eq(PageRequest.of(0, 101))); // 100 + 1
        }
    }

    @Test
    void testGetMessagesWithBeforeCursor() {
        // given
        String chatId = "chat-123";
        String userId = "user-123";
        Instant beforeTimestamp = Instant.parse("2024-01-01T12:00:00Z");
        String before = beforeTimestamp.toString();
        int limit = 10;
        UserContext userContext = new UserContext(userId, "user123", emptyList());

        Member member = new Member(userId, "user123");
        Chat chat = new Chat(chatId, "Test Chat", List.of(member), userId, Instant.now(), Instant.now(), Instant.now());

        Message message1 = new Message("msg-1", chatId, userId, "encrypted1", Instant.now());
        List<Message> messages = List.of(message1);

        Pageable pageable = PageRequest.of(0, limit + 1);

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);

            when(chatService.validateChatMembership(chatId, userId)).thenReturn(chat);
            when(messageRepository.findByChatIdAndCreatedAtLessThanOrderByCreatedAtDescIdDesc(chatId, beforeTimestamp, pageable)).thenReturn(messages);
            when(messageDecryptionService.getDecryptedMessage(message1, chatId)).thenReturn("decrypted1");

            PagedMessageResponse result = messageService.get(chatId, limit, before, null);

            // then
            assertNotNull(result);
            assertEquals(1, result.messages().size());
            assertEquals("decrypted1", result.messages().getFirst().message());
            assertEquals("user123", result.messages().getFirst().username());
            assertFalse(result.hasMore());

            verify(chatService).validateChatMembership(chatId, userId);
        }
    }

    @Test
    void testGetMessagesWithInvalidCursor() {
        // given
        String chatId = "chat-123";
        String userId = "user-123";
        String invalidCursor = "not-a-timestamp";
        UserContext userContext = new UserContext(userId, "user123", emptyList());

        Member member = new Member(userId, "user123");
        Chat chat = new Chat(chatId, "Test Chat", List.of(member), userId, Instant.now(), Instant.now(), Instant.now());

        // when & then
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);
            when(chatService.validateChatMembership(chatId, userId)).thenReturn(chat);

            assertThrows(BadRequestException.class, () ->
                messageService.get(chatId, 10, null, invalidCursor)
            );
        }
    }

    @Test
    void testGetMessageFromAnotherChatIsNotFound() {
        String userId = "user-123";
        UserContext userContext = new UserContext(userId, "user123", emptyList());
        Chat myChat = new Chat("my-chat", "Mine", List.of(new Member(userId, "user123")), userId, Instant.now(), Instant.now(), Instant.now());
        Message otherChatMessage = new Message("msg-other", "other-chat", "someone", "encrypted", Instant.now());

        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);
            when(chatService.validateChatMembership("my-chat", userId)).thenReturn(myChat);
            when(messageRepository.findById("msg-other")).thenReturn(Optional.of(otherChatMessage));

            assertThrows(NotFoundException.class, () -> messageService.get("my-chat", "msg-other"));
            verifyNoInteractions(messageDecryptionService);
        }
    }

    @Test
    void testDeleteMessageFromAnotherChatIsNotFound() {
        String userId = "user-123";
        UserContext userContext = new UserContext(userId, "user123", emptyList());
        Chat myChat = new Chat("my-chat", "Mine", List.of(new Member(userId, "user123")), userId, Instant.now(), Instant.now(), Instant.now());
        Message ownMessageElsewhere = new Message("msg-1", "other-chat", userId, "encrypted", Instant.now());

        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);
            when(chatService.validateChatMembership("my-chat", userId)).thenReturn(myChat);
            when(messageRepository.findById("msg-1")).thenReturn(Optional.of(ownMessageElsewhere));

            assertThrows(NotFoundException.class, () -> messageService.delete("my-chat", "msg-1"));
            verify(messageRepository, never()).save(any(Message.class));
        }
    }

    private static final String CHAT_ID = "chat-123";
    private static final String USER_ID = "user-123";
    private static final UserContext USER = new UserContext(USER_ID, "user123", emptyList());
    private static final Chat CHAT = new Chat(CHAT_ID, "Test Chat", List.of(new Member(USER_ID, "user123")), USER_ID, Instant.now(), Instant.now(), Instant.now());

    /** Messages with increasing ULID ids, oldest first, all sharing one createdAt. */
    private List<Message> orderedMessages(int count) {
        Instant sameMillisecond = Instant.parse("2024-01-01T10:00:00Z");
        List<Message> messages = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Message m = new Message(UlidCreator.getMonotonicUlid().toString(), CHAT_ID, USER_ID, "enc" + i, sameMillisecond);
            messages.add(m);
            when(messageDecryptionService.getDecryptedMessage(m, CHAT_ID)).thenReturn("m" + i);
        }
        return messages;
    }

    @Test
    void testCursorsAreMessageIds() {
        List<Message> asc = orderedMessages(3);
        List<Message> desc = new ArrayList<>(asc).reversed();

        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(USER);
            when(chatService.validateChatMembership(CHAT_ID, USER_ID)).thenReturn(CHAT);
            when(messageRepository.findByChatIdOrderByIdDesc(CHAT_ID, PageRequest.of(0, 11))).thenReturn(desc);

            PagedMessageResponse result = messageService.get(CHAT_ID, 10, null, null);

            assertEquals(asc.get(2).id(), result.prevCursor());
            assertEquals(asc.get(0).id(), result.nextCursor());
        }
    }

    @Test
    void testBeforeIdCursorPagesById() {
        List<Message> asc = orderedMessages(4);
        String cursor = asc.get(3).id();

        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(USER);
            when(chatService.validateChatMembership(CHAT_ID, USER_ID)).thenReturn(CHAT);
            when(messageRepository.findByChatIdAndIdLessThanOrderByIdDesc(CHAT_ID, cursor, PageRequest.of(0, 3)))
                    .thenReturn(List.of(asc.get(2), asc.get(1), asc.get(0)));

            PagedMessageResponse result = messageService.get(CHAT_ID, 2, cursor.toLowerCase(), null);

            // Messages sharing a millisecond are still paged without gaps.
            assertEquals(List.of("m2", "m1"), result.messages().stream().map(MessageResponse::message).toList());
            assertTrue(result.hasMore());
            assertEquals(asc.get(1).id(), result.nextCursor());
            verify(messageRepository, never()).findByChatIdAndCreatedAtLessThanOrderByCreatedAtDescIdDesc(any(), any(), any());
        }
    }

    @Test
    void testAfterCursorWithMoreThanLimitKeepsMessagesClosestToCursor() {
        List<Message> asc = orderedMessages(4);
        String cursor = UlidCreator.getMonotonicUlid().toString();
        // The repository returns limit + 1 messages after the cursor, oldest first.
        List<Message> afterCursor = new ArrayList<>(asc.subList(0, 3));

        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(USER);
            when(chatService.validateChatMembership(CHAT_ID, USER_ID)).thenReturn(CHAT);
            when(messageRepository.findByChatIdAndIdGreaterThanOrderByIdAsc(CHAT_ID, cursor, PageRequest.of(0, 3)))
                    .thenReturn(afterCursor);

            PagedMessageResponse result = messageService.get(CHAT_ID, 2, null, cursor);

            // The two oldest new messages, newest first; the third comes on the next poll.
            assertEquals(List.of("m1", "m0"), result.messages().stream().map(MessageResponse::message).toList());
            assertTrue(result.hasMore());
            assertEquals(asc.get(1).id(), result.prevCursor());
        }
    }

    @Test
    void testTimestampAfterCursorFromOlderClientsKeepsMessagesClosestToCursor() {
        List<Message> asc = orderedMessages(3);
        Instant cursor = Instant.parse("2024-01-01T09:00:00Z");

        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(USER);
            when(chatService.validateChatMembership(CHAT_ID, USER_ID)).thenReturn(CHAT);
            when(messageRepository.findByChatIdAndCreatedAtGreaterThanOrderByCreatedAtAscIdAsc(CHAT_ID, cursor, PageRequest.of(0, 3)))
                    .thenReturn(new ArrayList<>(asc));

            PagedMessageResponse result = messageService.get(CHAT_ID, 2, null, cursor.toString());

            assertEquals(List.of("m1", "m0"), result.messages().stream().map(MessageResponse::message).toList());
            assertEquals(asc.get(1).id(), result.prevCursor());
        }
    }

    @Test
    void testRejectsLimitBelowOne() {
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(USER);
            when(chatService.validateChatMembership(CHAT_ID, USER_ID)).thenReturn(CHAT);

            assertThrows(BadRequestException.class, () -> messageService.get(CHAT_ID, 0, null, null));
            assertThrows(BadRequestException.class, () -> messageService.get(CHAT_ID, -5, null, null));
        }
    }

    @Test
    void testSaveRejectsEmptyOrTooLongMessages() {
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(USER);
            when(chatService.validateChatMembership(CHAT_ID, USER_ID)).thenReturn(CHAT);

            assertThrows(BadRequestException.class, () -> messageService.save(CHAT_ID, null));
            assertThrows(BadRequestException.class, () -> messageService.save(CHAT_ID, "   "));
            assertThrows(BadRequestException.class, () -> messageService.save(CHAT_ID, "x".repeat(10_001)));
            verify(messageRepository, never()).save(any(Message.class));
        }
    }
}
