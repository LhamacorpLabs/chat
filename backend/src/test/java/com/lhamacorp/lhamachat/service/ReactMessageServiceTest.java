package com.lhamacorp.lhamachat.service;

import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.message.ReactMessage;
import com.lhamacorp.lhamachat.exception.ForbiddenException;
import com.lhamacorp.lhamachat.repository.message.ReactMessageRepository;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import com.lhamacorp.lhamachat.service.message.MessageService;
import com.lhamacorp.lhamachat.service.message.ReactMessageService;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.MockitoAnnotations;

import java.time.Instant;
import java.util.List;

import static java.util.Collections.emptyList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReactMessageServiceTest {

    private static final String CHAT_ID = "chat-123";
    private static final String USER_ID = "user-123";

    @Mock
    private MessageService messageService;

    @Mock
    private ChatService chatService;

    @Mock
    private ReactMessageRepository repository;

    private ReactMessageService reactMessageService;

    private final UserContext userContext = new UserContext(USER_ID, "user123", emptyList());

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        reactMessageService = new ReactMessageService(messageService, chatService, repository);
    }

    @Test
    void testFindChatReactsFromMessage() {
        // given
        ReactMessage react = new ReactMessage("r-1", CHAT_ID, "01J000000000000000000000B", USER_ID, ReactMessage.Type.LIKE, Instant.now());
        when(repository.findAllByChatIdAndMessageIdGreaterThanEqual(CHAT_ID, "01J000000000000000000000A")).thenReturn(List.of(react));

        // when
        List<ReactMessage> result;
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);
            result = reactMessageService.findChatReacts(CHAT_ID, "01J000000000000000000000A");
        }

        // then
        assertEquals(List.of(react), result);
        verify(chatService).validateChatMembership(CHAT_ID, USER_ID);
        verify(repository, never()).findAllByChatId(any());
    }

    @Test
    void testFindChatReactsWithoutFromReturnsWholeChat() {
        // given
        when(repository.findAllByChatId(CHAT_ID)).thenReturn(emptyList());

        // when
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);
            reactMessageService.findChatReacts(CHAT_ID, null);
        }

        // then
        verify(repository).findAllByChatId(CHAT_ID);
        verify(repository, never()).findAllByChatIdAndMessageIdGreaterThanEqual(any(), any());
    }

    @Test
    void testFindChatReactsRejectsNonMembers() {
        // given
        when(chatService.validateChatMembership(CHAT_ID, USER_ID)).thenThrow(new ForbiddenException("forbidden"));

        // when / then
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);
            assertThrows(ForbiddenException.class, () -> reactMessageService.findChatReacts(CHAT_ID, "01J000000000000000000000A"));
        }

        verifyNoInteractions(repository);
    }

    @Test
    void testFindReactsRejectsNonMembers() {
        when(chatService.validateChatMembership(CHAT_ID, USER_ID)).thenThrow(new ForbiddenException("forbidden"));

        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);
            assertThrows(ForbiddenException.class, () -> reactMessageService.findReacts(CHAT_ID, "01J000000000000000000000A"));
        }

        verifyNoInteractions(repository);
    }

    @Test
    void testReactRejectsUnknownType() {
        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(userContext);
            assertThrows(BadRequestException.class, () -> reactMessageService.react(CHAT_ID, "msg-1", "WOW"));
        }

        verifyNoInteractions(messageService, repository);
    }
}
