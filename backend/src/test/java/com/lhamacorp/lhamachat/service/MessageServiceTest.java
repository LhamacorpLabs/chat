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
import com.lhamacorp.lhamachat.service.message.MessageDecryptionService;
import com.lhamacorp.lhamachat.service.message.MessageService;
import com.lhamacorp.lhamachat.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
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

    private MessageService messageService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        messageService = new MessageService(messageRepository, chatService, messageDecryptionService);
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
            when(messageRepository.findByChatIdOrderByCreatedAtDesc(chatId, pageable)).thenReturn(messages);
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
            when(messageRepository.findByChatIdOrderByCreatedAtDesc(eq(chatId), any(Pageable.class))).thenReturn(List.of());

            messageService.get(chatId, limit, null, null);

            // then
            verify(messageRepository).findByChatIdOrderByCreatedAtDesc(eq(chatId), eq(PageRequest.of(0, 101))); // 100 + 1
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

            assertThrows(IllegalArgumentException.class, () ->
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
}
