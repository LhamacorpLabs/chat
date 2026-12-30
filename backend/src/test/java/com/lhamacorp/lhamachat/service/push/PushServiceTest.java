package com.lhamacorp.lhamachat.service.push;

import com.lhamacorp.lhamachat.api.message.dto.MessageResponse;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.domain.push.PushSubscription;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.repository.chat.ChatRepository;
import com.lhamacorp.lhamachat.repository.push.PushSubscriptionRepository;
import com.lhamacorp.lhamachat.service.presence.PresenceService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PushServiceTest {

    private static final String ENDPOINT = "https://web.push.apple.com/abc";
    private static final String P256DH = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";
    private static final String AUTH = "BTBZMqHH6r4Tts7J_aSIgg";

    private final PushSubscriptionRepository repository = mock(PushSubscriptionRepository.class);
    private final ChatRepository chatRepository = mock(ChatRepository.class);
    private final WebPushSender sender = mock(WebPushSender.class);
    private final PresenceService presence = mock(PresenceService.class);
    private final PushService service = new PushService(repository, chatRepository, sender, new ObjectMapper(),
            presence, Duration.ofMillis(200));

    private final MessageResponse message =
            new MessageResponse("m1", "c1", 1, 1, "u1", "alice", "secret text", java.util.Map.of(), Instant.now());

    @BeforeEach
    void setUp() {
        UserContextHolder.set(new UserContext("u2", "bob", List.of()));
        when(chatRepository.findById("c1")).thenReturn(Optional.of(new Chat("c1", "general",
                List.of(new Member("u1", "alice"), new Member("u2", "bob")), "u1", Instant.now(), Instant.now(), null, 0L)));
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    private static PushSubscription subscription(String endpoint, List<String> muted) {
        return new PushSubscription(endpoint, "u2", P256DH, AUTH, muted, null, Instant.now());
    }

    @Test
    void notifiesOtherMembersWithAPreview() throws Exception {
        PushSubscription subscription = subscription(ENDPOINT, List.of());
        when(repository.findByUserIdIn(List.of("u2"))).thenReturn(List.of(subscription));
        when(sender.send(any(), any())).thenReturn(201);

        service.deliver(message);

        ArgumentCaptor<byte[]> payload = ArgumentCaptor.forClass(byte[].class);
        verify(sender, timeout(1000)).send(eq(subscription), payload.capture());
        String json = new String(payload.getValue());
        assertTrue(json.contains("alice: secret text"), json);
    }

    @Test
    void previewsOnlyTheStartOfTheText() throws Exception {
        assertEquals("alice: hi there", bodyFor("reply:m0\nhi\nthere\nimage:i1"));
        assertEquals("alice sent an image", bodyFor("image:i1"));
        assertEquals("alice: " + "😀".repeat(100) + "…", bodyFor("😀".repeat(101)));
    }

    private String bodyFor(String content) throws Exception {
        reset(sender);
        when(repository.findByUserIdIn(List.of("u2"))).thenReturn(List.of(subscription(ENDPOINT, List.of())));
        when(sender.send(any(), any())).thenReturn(201);

        service.deliver(new MessageResponse("m1", "c1", 1, 1, "u1", "alice", content, java.util.Map.of(), Instant.now()));

        ArgumentCaptor<byte[]> payload = ArgumentCaptor.forClass(byte[].class);
        verify(sender, timeout(1000)).send(any(), payload.capture());
        return new ObjectMapper().readTree(payload.getValue()).get("body").asString();
    }

    @Test
    void leavesTheTextOutWhenTheDeviceHidesIt() throws Exception {
        when(repository.findByUserIdIn(List.of("u2"))).thenReturn(List.of(
                new PushSubscription(ENDPOINT, "u2", P256DH, AUTH, List.of(), true, Instant.now())));
        when(sender.send(any(), any())).thenReturn(201);

        service.deliver(message);

        ArgumentCaptor<byte[]> payload = ArgumentCaptor.forClass(byte[].class);
        verify(sender, timeout(1000)).send(any(), payload.capture());
        String json = new String(payload.getValue());
        assertTrue(json.contains("New message from alice"), json);
        assertFalse(json.contains("secret text"), json);
    }

    @Test
    void skipsDevicesThatMutedTheChat() throws Exception {
        PushSubscription heard = subscription(ENDPOINT, List.of("other"));
        when(repository.findByUserIdIn(List.of("u2")))
                .thenReturn(List.of(subscription(ENDPOINT + "-muted", List.of("c1")), heard));
        when(sender.send(any(), any())).thenReturn(201);

        service.deliver(message);

        verify(sender, timeout(1000)).send(eq(heard), any());
        verify(sender, after(100).times(1)).send(any(), any());
    }

    @Test
    void skipsUsersWhoAreCaughtUp() throws Exception {
        when(presence.caughtUp("c1", List.of("u2"), message.createdAt())).thenReturn(Set.of("u2"));

        service.deliver(message);

        verify(repository, never()).findByUserIdIn(any());
        verify(sender, after(100).never()).send(any(), any());
    }

    @Test
    void waitsBeforePushingANewMessage() throws Exception {
        when(repository.findByUserIdIn(List.of("u2"))).thenReturn(List.of(subscription(ENDPOINT, List.of())));
        when(sender.send(any(), any())).thenReturn(201);

        service.notifyNewMessage(message);

        verify(presence, after(100).never()).caughtUp(any(), any(), any());
        verify(sender, timeout(1000)).send(any(), any());
    }

    @Test
    void pushesWaitingMessagesBeforeShuttingDown() throws Exception {
        PushService slow = new PushService(repository, chatRepository, sender, new ObjectMapper(),
                presence, Duration.ofMinutes(1));
        when(repository.findByUserIdIn(List.of("u2"))).thenReturn(List.of(subscription(ENDPOINT, List.of())));
        when(sender.send(any(), any())).thenReturn(201);

        slow.notifyNewMessage(message);
        assertTimeoutPreemptively(Duration.ofSeconds(5), slow::shutdown);

        verify(sender).send(any(), any());
    }

    @Test
    void forgetsExpiredSubscriptions() throws Exception {
        when(repository.findByUserIdIn(List.of("u2"))).thenReturn(List.of(subscription(ENDPOINT, List.of())));
        when(sender.send(any(), any())).thenReturn(410);

        service.deliver(message);

        verify(repository, timeout(1000)).deleteById(ENDPOINT);
    }

    @Test
    void savesSubscriptionsForTheCurrentUser() {
        service.subscribe(ENDPOINT, P256DH, AUTH, null, null);

        ArgumentCaptor<PushSubscription> saved = ArgumentCaptor.forClass(PushSubscription.class);
        verify(repository).save(saved.capture());
        assertEquals("u2", saved.getValue().userId());
        assertEquals(List.of(), saved.getValue().mutedChatIds());
    }

    @Test
    void rejectsEndpointsThatAreNotPushServices() {
        for (String endpoint : new String[]{null, "http://web.push.apple.com/a", "https://localhost/a",
                "https://evilpush.apple.com.example.com/a", "https://web.push.apple.com:8443/a",
                "https://user@web.push.apple.com/a"}) {
            assertThrows(BadRequestException.class, () -> service.subscribe(endpoint, P256DH, AUTH, null, null), endpoint);
        }
        verify(repository, never()).save(any());
    }
}
