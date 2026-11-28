package com.lhamacorp.lhamachat.api.mqtt;

import com.lhamacorp.lhamachat.client.AuthClient;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@RestController
@RequestMapping("api/mqtt")
public class MqttAuthController {

    private final AuthClient authClient;
    private final ChatService chatService;
    private final String superuserUsername;

    public MqttAuthController(AuthClient authClient,
                              ChatService chatService,
                              @Value("${mqtt.username:}") String superuserUsername) {
        this.authClient = authClient;
        this.chatService = chatService;
        this.superuserUsername = superuserUsername;
    }

    @PostMapping("auth")
    public ResponseEntity<Void> authenticate(@RequestParam String username, @RequestParam String password) {
        if (isSuperuser(username, password)) {
            return ResponseEntity.ok().build();
        }
        try {
            authClient.current("Bearer " + password);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.status(UNAUTHORIZED).build();
        }
    }

    @PostMapping("superuser")
    public ResponseEntity<Void> superuser(@RequestParam String username) {
        if (superuserUsername != null && !superuserUsername.isBlank() && superuserUsername.equals(username)) {
            return ResponseEntity.ok().build();
        }
        return ResponseEntity.status(FORBIDDEN).build();
    }

    @PostMapping("acl")
    public ResponseEntity<Void> checkAcl(@RequestParam String username,
                                         @RequestParam String topic,
                                         @RequestParam String acc,
                                         @RequestParam(required = false) String clientid) {
        if (superuserUsername != null && superuserUsername.equals(username)) {
            return ResponseEntity.ok().build();
        }

        try {
            UserContext user = authClient.current("Bearer " + username);

            String chatId = extractChatIdFromTopic(topic);
            if (chatId == null) {
                return ResponseEntity.status(FORBIDDEN).build();
            }

            chatService.validateChatMembership(chatId, user.id());
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.status(FORBIDDEN).build();
        }
    }

    private boolean isSuperuser(String username, String password) {
        return superuserUsername != null && !superuserUsername.isBlank()
                && superuserUsername.equals(username) && superuserUsername.equals(password);
    }

    private String extractChatIdFromTopic(String topic) {
        if (topic == null) return null;
        String[] parts = topic.split("/");
        if (parts.length >= 3 && "chat".equals(parts[0])
                && ("messages".equals(parts[2]) || "typing".equals(parts[2]))) {
            return parts[1];
        }
        return null;
    }
}
