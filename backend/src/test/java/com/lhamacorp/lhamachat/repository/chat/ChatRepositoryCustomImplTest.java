package com.lhamacorp.lhamachat.repository.chat;

import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.support.MongoTestDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class ChatRepositoryCustomImplTest {

    private static final Instant NOW = Instant.parse("2024-01-01T10:00:00Z");
    private static final Member OWNER = new Member("owner", "Owner");

    private MongoTemplate mongo;
    private ChatRepositoryCustomImpl repository;

    @BeforeEach
    void setUp() {
        mongo = MongoTestDatabase.newTemplate("chat-repository-test");
        mongo.dropCollection(Chat.class);
        repository = new ChatRepositoryCustomImpl(mongo);
        mongo.save(new Chat("c1", "Chat", List.of(OWNER), OWNER.id(), NOW, NOW, null, 0L));
    }

    private List<String> memberIds() {
        return mongo.findById("c1", Chat.class).members().stream().map(Member::id).toList();
    }

    @Test
    void addMemberAddsOnce() {
        Member alice = new Member("alice", "Alice");

        assertTrue(repository.addMember("c1", alice, NOW).isPresent());
        assertTrue(repository.addMember("c1", alice, NOW).isEmpty());
        assertEquals(List.of("owner", "alice"), memberIds());
    }

    @Test
    void addMemberToMissingChatIsEmpty() {
        assertTrue(repository.addMember("missing", new Member("alice", "Alice"), NOW).isEmpty());
    }

    @Test
    void removeMemberRemovesOnlyThatMember() {
        repository.addMember("c1", new Member("alice", "Alice"), NOW);
        repository.addMember("c1", new Member("bob", "Bob"), NOW);

        Chat updated = repository.removeMember("c1", "alice", NOW.plusSeconds(1)).orElseThrow();

        assertEquals(List.of("owner", "bob"), updated.members().stream().map(Member::id).toList());
        assertEquals(NOW.plusSeconds(1), updated.updatedAt());
        assertEquals(List.of("owner", "bob"), memberIds());
    }

    @Test
    void removeMemberFromMissingChatIsEmpty() {
        assertTrue(repository.removeMember("missing", "alice", NOW).isEmpty());
    }

    @Test
    void concurrentJoinsAndRemovalsAreNotLost() throws Exception {
        repository.addMember("c1", new Member("leaver", "Leaver"), NOW);

        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<?>> tasks = new ArrayList<>();
            IntStream.range(0, 20).forEach(i -> tasks.add(pool.submit(() ->
                    repository.addMember("c1", new Member("user" + i, "User " + i), NOW))));
            tasks.add(pool.submit(() -> repository.removeMember("c1", "leaver", NOW)));
            for (Future<?> task : tasks) {
                task.get();
            }
        } finally {
            pool.shutdown();
        }

        List<String> ids = memberIds();
        assertEquals(21, ids.size(), ids.toString());
        assertTrue(ids.contains("owner"));
        assertTrue(IntStream.range(0, 20).allMatch(i -> ids.contains("user" + i)));
    }
}
