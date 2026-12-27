package com.lhamacorp.lhamachat.service.push;

import com.lhamacorp.lhamachat.api.message.dto.MessageResponse;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.domain.push.PushSubscription;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.repository.chat.ChatRepository;
import com.lhamacorp.lhamachat.repository.push.PushSubscriptionRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
public class PushService {

    private static final Logger log = LoggerFactory.getLogger(PushService.class);

    private static final int MAX_ENDPOINT_LENGTH = 2048;
    private static final int MAX_MUTED_CHATS = 500;
    // The server posts to the endpoint a client sends, so only real push services are accepted.
    private static final List<String> PUSH_HOSTS = List.of(
            "push.apple.com", "fcm.googleapis.com", "push.services.mozilla.com", "notify.windows.com");

    private final PushSubscriptionRepository repository;
    private final ChatRepository chatRepository;
    private final WebPushSender sender;
    private final ObjectMapper objectMapper;
    // Sending must not delay the request that saved the message.
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public PushService(PushSubscriptionRepository repository,
                       ChatRepository chatRepository,
                       WebPushSender sender,
                       ObjectMapper objectMapper) {
        this.repository = repository;
        this.chatRepository = chatRepository;
        this.sender = sender;
        this.objectMapper = objectMapper;
    }

    public String publicKey() {
        return sender.publicKey();
    }

    public void subscribe(String endpoint, String p256dh, String auth, List<String> mutedChatIds) {
        validateEndpoint(endpoint);
        validateKey(p256dh, 65);
        validateKey(auth, 16);
        List<String> muted = mutedChatIds == null ? List.of() : mutedChatIds;
        if (muted.size() > MAX_MUTED_CHATS) {
            throw new BadRequestException("Too many muted chats");
        }

        repository.save(new PushSubscription(endpoint, UserContextHolder.get().id(), p256dh, auth, muted, Instant.now()));
    }

    public void unsubscribe(String endpoint) {
        validateEndpoint(endpoint);
        String userId = UserContextHolder.get().id();
        repository.findById(endpoint)
                .filter(subscription -> subscription.userId().equals(userId))
                .ifPresent(subscription -> repository.deleteById(endpoint));
    }

    public void notifyNewMessage(MessageResponse message) {
        if (sender.publicKey() != null) {
            executor.execute(() -> deliver(message));
        }
    }

    void deliver(MessageResponse message) {
        try {
            Chat chat = chatRepository.findById(message.chatId()).orElse(null);
            if (chat == null) {
                return;
            }
            List<String> recipients = chat.members().stream()
                    .map(Member::id)
                    .filter(id -> !id.equals(message.userId()))
                    .toList();
            if (recipients.isEmpty()) {
                return;
            }

            // Who and where only: message text stays off lock screens.
            byte[] payload = objectMapper.writeValueAsBytes(Map.of(
                    "chatId", chat.id(),
                    "title", chat.name(),
                    "body", "New message from " + message.username()));

            repository.findByUserIdIn(recipients).stream()
                    .filter(subscription -> !subscription.mutedChatIds().contains(chat.id()))
                    .forEach(subscription -> executor.execute(() -> send(subscription, payload)));
        } catch (RuntimeException e) {
            log.error("Failed to notify chat {}", message.chatId(), e);
        }
    }

    // Endpoints are secrets, so only their host is logged.
    private void send(PushSubscription subscription, byte[] payload) {
        String host = URI.create(subscription.endpoint()).getHost();
        try {
            int status = sender.send(subscription, payload);
            if (status == 404 || status == 410) {
                repository.deleteById(subscription.endpoint());
            } else if (status >= 300) {
                log.warn("Push service {} answered {}", host, status);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("Failed to push to {}: {}", host, e.getClass().getSimpleName());
        }
    }

    private static void validateEndpoint(String endpoint) {
        if (endpoint != null && endpoint.length() <= MAX_ENDPOINT_LENGTH) {
            try {
                URI uri = URI.create(endpoint);
                String host = uri.getHost();
                if ("https".equals(uri.getScheme()) && host != null && uri.getUserInfo() == null && uri.getPort() == -1
                        && PUSH_HOSTS.stream().anyMatch(known -> host.equals(known) || host.endsWith("." + known))) {
                    return;
                }
            } catch (IllegalArgumentException ignored) {
                // Falls through to the error below.
            }
        }
        throw new BadRequestException("Invalid push endpoint");
    }

    private static void validateKey(String key, int bytes) {
        try {
            if (key != null && Base64.getUrlDecoder().decode(key).length == bytes) {
                return;
            }
        } catch (IllegalArgumentException ignored) {
            // Falls through to the error below.
        }
        throw new BadRequestException("Invalid push key");
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }
}
