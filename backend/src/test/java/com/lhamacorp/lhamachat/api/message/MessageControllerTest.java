package com.lhamacorp.lhamachat.api.message;

import com.lhamacorp.lhamachat.api.message.dto.CreateMessageRequest;
import com.lhamacorp.lhamachat.api.message.dto.MessageResponse;
import com.lhamacorp.lhamachat.service.message.FavoriteMessageService;
import com.lhamacorp.lhamachat.service.message.MessageService;
import com.lhamacorp.lhamachat.service.message.MqttPublisherService;
import com.lhamacorp.lhamachat.service.push.PushService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.mockito.Mockito.*;

class MessageControllerTest {

    private static final MessageResponse MESSAGE =
            new MessageResponse("m1", "c1", 1, 1, "u1", "alice", "hi", Map.of(), Instant.now());

    private final MessageService messages = mock(MessageService.class);
    private final MqttPublisherService mqtt = mock(MqttPublisherService.class);
    private final PushService push = mock(PushService.class);
    private final MessageController controller =
            new MessageController(messages, mock(FavoriteMessageService.class), mqtt, push);

    @Test
    void newMessageIsPublishedAndPushed() {
        when(messages.send("c1", "m1", "hi")).thenReturn(new MessageService.Sent(MESSAGE, true));
        controller.send("c1", new CreateMessageRequest("m1", "hi"));

        verify(mqtt).publish("chat/c1/messages", MESSAGE);
        verify(push).notifyNewMessage(MESSAGE);
    }

    @Test
    void repeatedMessageIsPublishedAgainButNotPushed() {
        when(messages.send("c1", "m1", "hi")).thenReturn(new MessageService.Sent(MESSAGE, false));
        controller.send("c1", new CreateMessageRequest("m1", "hi"));

        verify(mqtt).publish("chat/c1/messages", MESSAGE);
        verifyNoInteractions(push);
    }

    @Test
    void deletesAndReactionsArePublishedButNeverPushed() {
        when(messages.delete("c1", "m1")).thenReturn(MESSAGE);
        when(messages.react("c1", "m1", "LIKE")).thenReturn(MESSAGE);
        controller.delete("c1", "m1");
        controller.react("c1", "m1", "LIKE");

        verify(mqtt, times(2)).publish("chat/c1/messages", MESSAGE);
        verifyNoInteractions(push);
    }
}
