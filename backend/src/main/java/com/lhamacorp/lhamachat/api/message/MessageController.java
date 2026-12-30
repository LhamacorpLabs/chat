package com.lhamacorp.lhamachat.api.message;

import com.lhamacorp.lhamachat.api.message.dto.*;
import com.lhamacorp.lhamachat.service.message.FavoriteMessageService;
import com.lhamacorp.lhamachat.service.message.MessageService;
import com.lhamacorp.lhamachat.service.message.MqttPublisherService;
import com.lhamacorp.lhamachat.service.push.PushService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.ResponseEntity.ok;
import static org.springframework.http.ResponseEntity.status;

@RestController
@RequestMapping("api/chats/{chatId}/messages")
public class MessageController {

    private final MessageService messageService;
    private final FavoriteMessageService favoriteMessageService;
    private final MqttPublisherService mqttPublisher;
    private final PushService pushService;

    public MessageController(MessageService messageService,
                             FavoriteMessageService favoriteMessageService,
                             MqttPublisherService mqttPublisher,
                             PushService pushService) {
        this.messageService = messageService;
        this.favoriteMessageService = favoriteMessageService;
        this.mqttPublisher = mqttPublisher;
        this.pushService = pushService;
    }

    @GetMapping("{messageId}")
    public ResponseEntity<MessageResponse> get(@PathVariable String chatId, @PathVariable String messageId) {
        return ok(messageService.get(chatId, messageId));
    }

    @GetMapping
    public ResponseEntity<PagedMessageResponse> page(@PathVariable String chatId,
                                                     @RequestParam(defaultValue = "50") int limit,
                                                     @RequestParam(required = false) Long before) {
        return ok(messageService.page(chatId, limit, before));
    }

    @GetMapping("changes")
    public ResponseEntity<ChangesResponse> changes(@PathVariable String chatId, @RequestParam long after) {
        return ok(messageService.changes(chatId, after));
    }

    @PostMapping
    public ResponseEntity<MessageResponse> send(@PathVariable String chatId, @RequestBody CreateMessageRequest request) {
        MessageService.Sent sent = messageService.send(chatId, request.id(), request.message());
        publish(sent.message());
        if (sent.isNew()) {
            pushService.notifyNewMessage(sent.message());
        }
        return status(CREATED).body(sent.message());
    }

    @GetMapping("favorites")
    public ResponseEntity<List<FavoriteMessageResponse>> getFavorites(@PathVariable String chatId) {
        return ok(favoriteMessageService.findByChatId(chatId).stream().map(FavoriteMessageResponse::from).toList());
    }

    @PutMapping("{messageId}/favorites")
    public ResponseEntity<FavoriteMessageResponse> favorite(@PathVariable String chatId, @PathVariable String messageId) {
        favoriteMessageService.favorite(chatId, messageId);
        return ok().build();
    }

    @PutMapping("{messageId}/reacts")
    public ResponseEntity<MessageResponse> react(@PathVariable String chatId, @PathVariable String messageId, @RequestParam(required = false) String type) {
        return ok(publish(messageService.react(chatId, messageId, type)));
    }

    @DeleteMapping("{messageId}")
    public ResponseEntity<MessageResponse> delete(@PathVariable String chatId, @PathVariable String messageId) {
        return ok(publish(messageService.delete(chatId, messageId)));
    }

    private MessageResponse publish(MessageResponse message) {
        mqttPublisher.publish("chat/" + message.chatId() + "/messages", message);
        return message;
    }

}
