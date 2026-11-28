package com.lhamacorp.lhamachat.repository.invitation;

import com.lhamacorp.lhamachat.domain.invitation.Invitation;
import com.lhamacorp.lhamachat.support.MongoTestDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.lhamacorp.lhamachat.domain.invitation.InvitationStatus.ACTIVE;
import static com.lhamacorp.lhamachat.domain.invitation.InvitationStatus.USED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class InvitationRepositoryCustomImplTest {

    private MongoTemplate mongo;
    private InvitationRepositoryCustomImpl repository;

    @BeforeEach
    void setUp() {
        mongo = MongoTestDatabase.newTemplate("invitation-repository-test");
        mongo.dropCollection(Invitation.class);
        repository = new InvitationRepositoryCustomImpl(mongo);
        mongo.save(new Invitation("i1", "CODE1234", "c1", "owner", Instant.now(), ACTIVE, null));
    }

    @Test
    void claimMarksInvitationUsedOnce() {
        Invitation claimed = repository.claim("CODE1234", "alice").orElseThrow();

        assertEquals(USED, claimed.status());
        assertEquals("alice", claimed.usedBy());
        assertTrue(repository.claim("CODE1234", "bob").isEmpty());
        assertEquals("alice", mongo.findById("i1", Invitation.class).usedBy());
    }

    @Test
    void claimUnknownCodeIsEmpty() {
        assertTrue(repository.claim("UNKNOWN0", "alice").isEmpty());
    }

    @Test
    void concurrentClaimsSucceedExactlyOnce() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        int successes = 0;
        try {
            List<Future<Optional<Invitation>>> claims = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                String user = "user" + i;
                claims.add(pool.submit((Callable<Optional<Invitation>>) () -> repository.claim("CODE1234", user)));
            }
            for (Future<Optional<Invitation>> claim : claims) {
                if (claim.get().isPresent()) {
                    successes++;
                }
            }
        } finally {
            pool.shutdown();
        }

        assertEquals(1, successes);
    }
}
