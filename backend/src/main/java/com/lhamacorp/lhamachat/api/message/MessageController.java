package com.lhamacorp.lhamachat.api.message;

import com.lhamacorp.lhamachat.api.message.dto.*;
import com.lhamacorp.lhamachat.service.message.FavoriteMessageService;
import com.lhamacorp.lhamachat.service.message.MessageService;
import com.lhamacorp.lhamachat.service.message.MqttPublisherService;
import com.lhamacorp.lhamachat.service.message.ReactMessageService;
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
    private final ReactMessageService reactMessageService;
    private final MqttPublisherService mqttPublisher;
    private final PushService pushService;

    public MessageController(MessageService messageService,
                             FavoriteMessageService favoriteMessageService,
                             ReactMessageService reactMessageService,
                             MqttPublisherService mqttPublisher,
                             PushService pushService) {
        this.messageService = messageService;
        this.favoriteMessageService = favoriteMessageService;
        this.reactMessageService = reactMessageService;
        this.mqttPublisher = mqttPublisher;
        this.pushService = pushService;
    }

    @GetMapping("{messageId}")
    public ResponseEntity<MessageResponse> get(@PathVariable String chatId, @PathVariable String messageId) {
        return ok(messageService.get(chatId, messageId));
    }

    @GetMapping
    public ResponseEntity<PagedMessageResponse> get(@PathVariable String chatId,
                                                    @RequestParam(defaultValue = "10") int limit,
                                                    @RequestParam(required = false) String before,
                                                    @RequestParam(required = false) String after) {
        return ok(messageService.get(chatId, limit, before, after));
    }

    @PostMapping
    public ResponseEntity<MessageResponse> save(@PathVariable String chatId, @RequestBody CreateMessageRequest request) {
        MessageResponse savedMessage = messageService.save(chatId, request.message());
        mqttPublisher.publish("chat/" + chatId + "/messages", savedMessage);
        pushService.notifyNewMessage(savedMessage);
        return status(CREATED).body(savedMessage);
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

    @GetMapping("reacts")
    public ResponseEntity<List<ReactMessageResponse>> getChatReacts(@PathVariable String chatId, @RequestParam(required = false) String from) {
        return ok(reactMessageService.findChatReacts(chatId, from).stream().map(ReactMessageResponse::from).toList());
    }

    @GetMapping("{messageId}/reacts")
    public ResponseEntity<List<ReactMessageResponse>> getReacts(@PathVariable String chatId, @PathVariable String messageId) {
        return ok(reactMessageService.findReacts(chatId, messageId).stream().map(ReactMessageResponse::from).toList());
    }

    @PutMapping("{messageId}/reacts")
    public ResponseEntity<?> react(@PathVariable String chatId, @PathVariable String messageId, @RequestParam(required = false) String type) {
        reactMessageService.react(chatId, messageId, type);
        return ok().build();
    }

    @DeleteMapping("{messageId}")
    public ResponseEntity<MessageResponse> delete(@PathVariable String chatId, @PathVariable String messageId) {
        return ok(messageService.delete(chatId, messageId));
    }

}
