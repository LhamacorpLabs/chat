package com.lhamacorp.lhamachat.repository;

import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.domain.invitation.Invitation;
import com.lhamacorp.lhamachat.domain.message.FavoriteMessage;
import com.lhamacorp.lhamachat.domain.presence.ActiveDevice;
import com.lhamacorp.lhamachat.domain.presence.ReadPosition;
import com.lhamacorp.lhamachat.repository.chat.ChatRepository;
import com.lhamacorp.lhamachat.repository.invitation.InvitationRepository;
import com.lhamacorp.lhamachat.repository.message.FavoriteMessageRepository;
import com.lhamacorp.lhamachat.repository.presence.ActiveDeviceRepository;
import com.lhamacorp.lhamachat.repository.presence.ReadPositionRepository;
import com.lhamacorp.lhamachat.support.MongoTestDatabase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static com.lhamacorp.lhamachat.domain.invitation.InvitationStatus.ACTIVE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Boots the real repositories, so custom fragments and derived query names are checked. */
@Testcontainers(disabledWithoutDocker = true)
class RepositoryWiringTest {

    @Configuration
    @EnableMongoRepositories(basePackageClasses = RepositoryWiringTest.class)
    static class Config {
        @Bean
        MongoTemplate mongoTemplate() {
            MongoTemplate mongo = MongoTestDatabase.newTemplate("repository-wiring-test");
            mongo.getDb().drop();
            return mongo;
        }
    }

    private static AnnotationConfigApplicationContext context;

    @BeforeAll
    static void start() {
        context = new AnnotationConfigApplicationContext(Config.class);
    }

    @AfterAll
    static void stop() {
        context.close();
    }

    @Test
    void customFragmentsAreWiredIntoRepositories() {
        ChatRepository chats = context.getBean(ChatRepository.class);
        InvitationRepository invitations = context.getBean(InvitationRepository.class);
        Instant now = Instant.now();

        chats.save(new Chat("c1", "Chat", List.of(new Member("owner", "Owner")), "owner", now, now, null, 0L));
        assertEquals(2, chats.addMember("c1", new Member("alice", "Alice"), now).orElseThrow().members().size());
        assertEquals(1, chats.removeMember("c1", "alice", now).orElseThrow().members().size());

        invitations.save(new Invitation("i1", "CODE1234", "c1", "owner", now, ACTIVE, null));
        assertTrue(invitations.claim("CODE1234", "alice").isPresent());
        invitations.deleteByChatId("c1");
        assertEquals(0, invitations.count());
    }

    @Test
    void chatVersionAndLastMessageOnlyMoveForward() {
        ChatRepository chats = context.getBean(ChatRepository.class);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        chats.save(new Chat("c4", "Chat", List.of(), "owner", now, now, null, 0L));

        chats.advance("c4", 2, now);
        chats.advance("c4", 1, now.minusSeconds(60));
        assertEquals(now, chats.findById("c4").orElseThrow().lastMessageAt());
        assertEquals(2, chats.findById("c4").orElseThrow().version());

        chats.advance("c4", 3, null);
        assertEquals(now, chats.findById("c4").orElseThrow().lastMessageAt());
        assertEquals(3, chats.findById("c4").orElseThrow().version());
    }

    @Test
    void favoritesOfAChatCanBeDeleted() {
        FavoriteMessageRepository favorites = context.getBean(FavoriteMessageRepository.class);
        favorites.save(new FavoriteMessage("f1", "c2", "m1", "alice", Instant.now()));
        favorites.save(new FavoriteMessage("f2", "c3", "m2", "alice", Instant.now()));

        favorites.deleteByChatId("c2");
        assertEquals(List.of("f2"), favorites.findAll().stream().map(FavoriteMessage::id).toList());
    }

    @Test
    void readPositionsOnlyMoveForward() {
        ReadPositionRepository positions = context.getBean(ReadPositionRepository.class);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

        positions.advance("c3", "alice", now);
        positions.advance("c3", "alice", now.minusSeconds(60));

        assertEquals(new ReadPosition("c3:alice", "c3", "alice", now),
                positions.findById("c3:alice").orElseThrow());
        positions.deleteByChatId("c3");
        assertEquals(0, positions.count());
    }

    @Test
    void findsOnlyRecentlyActiveDevices() {
        ActiveDeviceRepository devices = context.getBean(ActiveDeviceRepository.class);
        Instant now = Instant.now();
        devices.save(new ActiveDevice("alice:d1", "alice", now));
        devices.save(new ActiveDevice("bob:d1", "bob", now.minusSeconds(600)));

        assertEquals(List.of("alice:d1"), devices
                .findByUserIdInAndActiveAtGreaterThan(List.of("alice", "bob"), now.minusSeconds(60))
                .stream().map(ActiveDevice::id).toList());
    }
}
