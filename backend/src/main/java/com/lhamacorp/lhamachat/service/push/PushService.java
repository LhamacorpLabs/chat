package com.lhamacorp.lhamachat.service.push;

import com.lhamacorp.lhamachat.api.message.dto.MessageResponse;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.domain.push.PushSubscription;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.repository.chat.ChatRepository;
import com.lhamacorp.lhamachat.repository.push.PushSubscriptionRepository;
import com.lhamacorp.lhamachat.service.presence.PresenceService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
public class PushService {

    private static final Logger log = LoggerFactory.getLogger(PushService.class);

    private static final int MAX_ENDPOINT_LENGTH = 2048;
    private static final int MAX_MUTED_CHATS = 500;
    private static final int MAX_PREVIEW_LENGTH = 100;
    private static final List<String> PUSH_HOSTS = List.of(
            "push.apple.com", "fcm.googleapis.com", "push.services.mozilla.com", "notify.windows.com");

    private final PushSubscriptionRepository repository;
    private final ChatRepository chatRepository;
    private final WebPushSender sender;
    private final ObjectMapper objectMapper;
    private final PresenceService presence;
    private final Duration delay;
    private final CountDownLatch stopping = new CountDownLatch(1);
    private final ExecutorService waiting = Executors.newVirtualThreadPerTaskExecutor();
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public PushService(PushSubscriptionRepository repository,
                       ChatRepository chatRepository,
                       WebPushSender sender,
                       ObjectMapper objectMapper,
                       PresenceService presence,
                       @Value("${chat.push.delay:10s}") Duration delay) {
        this.repository = repository;
        this.chatRepository = chatRepository;
        this.sender = sender;
        this.objectMapper = objectMapper;
        this.presence = presence;
        this.delay = delay;
    }

    public String publicKey() {
        return sender.publicKey();
    }

    public void subscribe(String endpoint, String p256dh, String auth, List<String> mutedChatIds, Boolean hidePreview) {
        validateEndpoint(endpoint);
        validateKey(p256dh, 65);
        validateKey(auth, 16);
        List<String> muted = mutedChatIds == null ? List.of() : mutedChatIds;
        if (muted.size() > MAX_MUTED_CHATS) {
            throw new BadRequestException("Too many muted chats");
        }

        repository.save(new PushSubscription(endpoint, UserContextHolder.get().id(), p256dh, auth, muted, hidePreview, Instant.now()));
    }

    /** Waits before pushing, so a message that is read right away doesn't ring other devices. */
    public void notifyNewMessage(MessageResponse message) {
        waiting.execute(() -> {
            try {
                stopping.await(delay.toMillis(), TimeUnit.MILLISECONDS);
                deliver(message);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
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
            Set<String> caughtUp = presence.caughtUp(chat.id(), recipients, message.createdAt());
            List<String> behind = recipients.stream().filter(id -> !caughtUp.contains(id)).toList();
            if (behind.isEmpty()) {
                return;
            }

            byte[] withText = payload(chat, preview(message));
            byte[] withoutText = payload(chat, "New message from " + message.username());

            repository.findByUserIdIn(behind).stream()
                    .filter(subscription -> !subscription.mutedChatIds().contains(chat.id()))
                    .forEach(subscription -> executor.execute(() -> send(subscription,
                            Boolean.TRUE.equals(subscription.hidePreview()) ? withoutText : withText)));
        } catch (RuntimeException e) {
            log.error("Failed to notify chat {}", message.chatId(), e);
        }
    }

    private byte[] payload(Chat chat, String body) {
        return objectMapper.writeValueAsBytes(Map.of("chatId", chat.id(), "title", chat.name(), "body", body));
    }

    private static String preview(MessageResponse message) {
        String text = message.message().lines()
                .map(String::strip)
                .filter(line -> !line.isEmpty() && !line.startsWith("reply:") && !line.startsWith("image:"))
                .collect(Collectors.joining(" "));
        if (text.isEmpty()) {
            return message.username() + " sent an image";
        }
        if (text.codePointCount(0, text.length()) > MAX_PREVIEW_LENGTH) {
            text = text.substring(0, text.offsetByCodePoints(0, MAX_PREVIEW_LENGTH)) + "…";
        }
        return message.username() + ": " + text;
    }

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
        }
        throw new BadRequestException("Invalid push key");
    }

    // Messages still waiting out their delay are pushed right away, before the app stops.
    @PreDestroy
    void shutdown() {
        stopping.countDown();
        waiting.close();
        executor.close();
    }
}
