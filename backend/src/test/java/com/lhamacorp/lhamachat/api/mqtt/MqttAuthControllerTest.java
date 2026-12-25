package com.lhamacorp.lhamachat.api.mqtt;

import com.lhamacorp.lhamachat.client.AuthClient;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.exception.ForbiddenException;
import com.lhamacorp.lhamachat.exception.UnauthorizedException;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MqttAuthControllerTest {

    private static final String SUPERUSER = "chat-server";
    private static final String SUPERUSER_PASSWORD = "broker-secret";
    private static final String READ = "1";
    private static final String WRITE = "2";
    private static final String READ_WRITE = "3";
    private static final String SUBSCRIBE = "4";

    @Mock
    private AuthClient authClient;

    @Mock
    private ChatService chatService;

    private MqttAuthController controller;
    private final MockHttpServletRequest request = new MockHttpServletRequest();

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        controller = new MqttAuthController(authClient, chatService, SUPERUSER, SUPERUSER_PASSWORD);
        when(authClient.current("Bearer token")).thenReturn(new UserContext("u1", "alice", List.of("USER")));
        when(authClient.current("Bearer bad")).thenThrow(new UnauthorizedException("invalid"));
    }

    // --- auth ---

    @Test
    void authAcceptsValidTokenAsUsernameAndPassword() {
        assertEquals(HttpStatus.OK, controller.authenticate("token", "token", request).getStatusCode());
    }

    @Test
    void authRejectsInvalidToken() {
        assertEquals(HttpStatus.UNAUTHORIZED, controller.authenticate("bad", "bad", request).getStatusCode());
    }

    @Test
    void authRejectsValidTokenWithDifferentUsername() {
        assertEquals(HttpStatus.UNAUTHORIZED, controller.authenticate("someone-else", "token", request).getStatusCode());
    }

    @Test
    void authAcceptsSuperuserWithConfiguredPassword() {
        assertEquals(HttpStatus.OK, controller.authenticate(SUPERUSER, SUPERUSER_PASSWORD, request).getStatusCode());
    }

    @Test
    void authRejectsSuperuserUsernameWithUserToken() {
        assertEquals(HttpStatus.UNAUTHORIZED, controller.authenticate(SUPERUSER, "token", request).getStatusCode());
        verify(authClient, never()).current(anyString());
    }

    @Test
    void authRejectsSuperuserUsernameAsPassword() {
        assertEquals(HttpStatus.UNAUTHORIZED, controller.authenticate(SUPERUSER, SUPERUSER, request).getStatusCode());
    }

    @Test
    void authRejectsSuperuserWhenNoPasswordIsConfigured() {
        MqttAuthController noPassword = new MqttAuthController(authClient, chatService, SUPERUSER, "");
        assertEquals(HttpStatus.UNAUTHORIZED, noPassword.authenticate(SUPERUSER, "", request).getStatusCode());
    }

    @Test
    void authBlocksAClientThatKeepsGuessingTheSuperuserPassword() {
        for (int i = 0; i < 5; i++) {
            assertEquals(HttpStatus.UNAUTHORIZED, controller.authenticate(SUPERUSER, "guess" + i, request).getStatusCode());
        }
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, controller.authenticate(SUPERUSER, SUPERUSER_PASSWORD, request).getStatusCode());

        MockHttpServletRequest other = new MockHttpServletRequest();
        other.setRemoteAddr("10.0.0.2");
        assertEquals(HttpStatus.OK, controller.authenticate(SUPERUSER, SUPERUSER_PASSWORD, other).getStatusCode());
        assertEquals(HttpStatus.OK, controller.authenticate("token", "token", request).getStatusCode());
    }

    // --- superuser ---

    @Test
    void superuserMatchesConfiguredUsername() {
        assertEquals(HttpStatus.OK, controller.superuser(SUPERUSER).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, controller.superuser("token").getStatusCode());
    }

    @Test
    void blankSuperuserIsNeverASuperuser() {
        MqttAuthController unconfigured = new MqttAuthController(authClient, chatService, "", "");
        assertEquals(HttpStatus.FORBIDDEN, unconfigured.superuser("").getStatusCode());
    }

    // --- acl ---

    @Test
    void aclAllowsMemberToReadAndSubscribeMessages() {
        assertEquals(HttpStatus.OK, controller.checkAcl("token", "chat/c1/messages", READ, null).getStatusCode());
        assertEquals(HttpStatus.OK, controller.checkAcl("token", "chat/c1/messages", SUBSCRIBE, null).getStatusCode());
        verify(chatService, times(2)).validateChatMembership("c1", "u1");
    }

    @Test
    void aclRejectsMemberPublishingMessages() {
        assertEquals(HttpStatus.FORBIDDEN, controller.checkAcl("token", "chat/c1/messages", WRITE, null).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, controller.checkAcl("token", "chat/c1/messages", READ_WRITE, null).getStatusCode());
    }

    @Test
    void aclAllowsMemberToPublishAndReadTyping() {
        assertEquals(HttpStatus.OK, controller.checkAcl("token", "chat/c1/typing", WRITE, null).getStatusCode());
        assertEquals(HttpStatus.OK, controller.checkAcl("token", "chat/c1/typing", SUBSCRIBE, null).getStatusCode());
    }

    @Test
    void aclRejectsNonMember() {
        doThrow(new ForbiddenException("no")).when(chatService).validateChatMembership(any(), any());
        assertEquals(HttpStatus.FORBIDDEN, controller.checkAcl("token", "chat/c1/typing", WRITE, null).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, controller.checkAcl("token", "chat/c1/messages", READ, null).getStatusCode());
    }

    @Test
    void aclRejectsInvalidToken() {
        assertEquals(HttpStatus.FORBIDDEN, controller.checkAcl("bad", "chat/c1/messages", READ, null).getStatusCode());
    }

    @Test
    void aclRejectsUnknownOrMalformedTopics() {
        assertEquals(HttpStatus.FORBIDDEN, controller.checkAcl("token", "chat/c1/other", READ, null).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, controller.checkAcl("token", "chat/c1/messages/extra", READ, null).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, controller.checkAcl("token", "chat/+/messages", READ, null).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, controller.checkAcl("token", "chat/#", READ, null).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, controller.checkAcl("token", "chat//messages", READ, null).getStatusCode());
    }

    @Test
    void aclRejectsUnparseableAccess() {
        assertEquals(HttpStatus.FORBIDDEN, controller.checkAcl("token", "chat/c1/typing", "write", null).getStatusCode());
    }

    @Test
    void aclAllowsSuperuserEverything() {
        assertEquals(HttpStatus.OK, controller.checkAcl(SUPERUSER, "chat/c1/messages", WRITE, null).getStatusCode());
    }

    @Test
    void aclDoesNotTreatEmptyUsernameAsSuperuserWhenUnconfigured() {
        MqttAuthController unconfigured = new MqttAuthController(authClient, chatService, "", "");
        when(authClient.current("Bearer ")).thenThrow(new UnauthorizedException("invalid"));
        assertEquals(HttpStatus.FORBIDDEN, unconfigured.checkAcl("", "chat/c1/messages", READ, null).getStatusCode());
    }
}
