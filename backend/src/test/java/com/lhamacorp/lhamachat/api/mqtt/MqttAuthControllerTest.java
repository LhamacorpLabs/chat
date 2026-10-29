package com.lhamacorp.lhamachat.api.mqtt;

import com.lhamacorp.lhamachat.client.AuthClient;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.exception.ForbiddenException;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MqttAuthControllerTest {

    @Mock
    private AuthClient authClient;

    @Mock
    private ChatService chatService;

    private MqttAuthController controller;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        controller = new MqttAuthController(authClient, chatService, "");
        when(authClient.current("Bearer token")).thenReturn(mock(UserContext.class));
    }

    @Test
    void aclAllowsMessagesTopicForMember() {
        assertEquals(HttpStatus.OK, controller.checkAcl("token", "chat/c1/messages", "1", null).getStatusCode());
    }

    @Test
    void aclAllowsTypingTopicForMember() {
        assertEquals(HttpStatus.OK, controller.checkAcl("token", "chat/c1/typing", "2", null).getStatusCode());
    }

    @Test
    void aclRejectsTypingTopicForNonMember() {
        doThrow(new ForbiddenException("no")).when(chatService).validateChatMembership(any(), any());
        assertEquals(HttpStatus.FORBIDDEN, controller.checkAcl("token", "chat/c1/typing", "2", null).getStatusCode());
    }

    @Test
    void aclRejectsUnknownTopic() {
        assertEquals(HttpStatus.FORBIDDEN, controller.checkAcl("token", "chat/c1/other", "1", null).getStatusCode());
    }
}
