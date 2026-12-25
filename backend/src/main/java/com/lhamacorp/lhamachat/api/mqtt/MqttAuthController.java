package com.lhamacorp.lhamachat.api.mqtt;

import com.lhamacorp.lhamachat.client.AuthClient;
import com.lhamacorp.lhamachat.config.RateLimiter;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;

import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@RestController
@RequestMapping("api/mqtt")
public class MqttAuthController {

    // Mosquitto auth plugin ACL access bits: 1 = read, 2 = write, 4 = subscribe.
    private static final int ACC_WRITE = 2;

    // Per client address: a wrong superuser password is only ever a guess or a misconfiguration.
    private final RateLimiter superuserFailures = new RateLimiter(5, Duration.ofMinutes(1));

    private final AuthClient authClient;
    private final ChatService chatService;
    private final String superuserUsername;
    private final String superuserPassword;

    public MqttAuthController(AuthClient authClient,
                              ChatService chatService,
                              @Value("${mqtt.username:}") String superuserUsername,
                              @Value("${mqtt.password:}") String superuserPassword) {
        this.authClient = authClient;
        this.chatService = chatService;
        this.superuserUsername = superuserUsername;
        this.superuserPassword = superuserPassword;
    }

    @PostMapping("auth")
    public ResponseEntity<Void> authenticate(@RequestParam String username,
                                             @RequestParam String password,
                                             HttpServletRequest request) {
        if (isSuperuser(username)) {
            String client = request.getRemoteAddr();
            if (superuserFailures.isExhausted(client)) {
                return ResponseEntity.status(TOO_MANY_REQUESTS).build();
            }
            if (hasSuperuserPassword(password)) {
                return ResponseEntity.ok().build();
            }
            superuserFailures.tryAcquire(client);
            return ResponseEntity.status(UNAUTHORIZED).build();
        }

        // The ACL hook only receives the username, so it must be the validated token.
        if (password == null || password.isBlank() || !password.equals(username)) {
            return ResponseEntity.status(UNAUTHORIZED).build();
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
        return isSuperuser(username)
                ? ResponseEntity.ok().build()
                : ResponseEntity.status(FORBIDDEN).build();
    }

    @PostMapping("acl")
    public ResponseEntity<Void> checkAcl(@RequestParam String username,
                                         @RequestParam String topic,
                                         @RequestParam String acc,
                                         @RequestParam(required = false) String clientid) {
        if (isSuperuser(username)) {
            return ResponseEntity.ok().build();
        }

        TopicRef ref = parseTopic(topic);
        if (ref == null) {
            return ResponseEntity.status(FORBIDDEN).build();
        }

        Integer access = parseAccess(acc);
        if (access == null) {
            return ResponseEntity.status(FORBIDDEN).build();
        }

        // Only the backend (superuser) publishes chat messages.
        if ("messages".equals(ref.kind()) && (access & ACC_WRITE) != 0) {
            return ResponseEntity.status(FORBIDDEN).build();
        }

        try {
            UserContext user = authClient.current("Bearer " + username);
            chatService.validateChatMembership(ref.chatId(), user.id());
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.status(FORBIDDEN).build();
        }
    }

    private boolean isSuperuser(String username) {
        return superuserUsername != null && !superuserUsername.isBlank()
                && superuserUsername.equals(username);
    }

    private boolean hasSuperuserPassword(String password) {
        if (superuserPassword == null || superuserPassword.isBlank() || password == null) {
            return false;
        }
        return MessageDigest.isEqual(
                superuserPassword.getBytes(StandardCharsets.UTF_8),
                password.getBytes(StandardCharsets.UTF_8));
    }

    private static Integer parseAccess(String acc) {
        try {
            return Integer.parseInt(acc.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private record TopicRef(String chatId, String kind) {
    }

    private static TopicRef parseTopic(String topic) {
        if (topic == null) return null;
        String[] parts = topic.split("/", -1);
        if (parts.length == 3 && "chat".equals(parts[0]) && isConcreteSegment(parts[1])
                && ("messages".equals(parts[2]) || "typing".equals(parts[2]))) {
            return new TopicRef(parts[1], parts[2]);
        }
        return null;
    }

    private static boolean isConcreteSegment(String segment) {
        return !segment.isBlank() && !segment.contains("+") && !segment.contains("#");
    }
}
