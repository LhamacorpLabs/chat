package com.lhamacorp.lhamachat.config;

import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.image.Image;
import com.lhamacorp.lhamachat.domain.invitation.Invitation;
import com.lhamacorp.lhamachat.domain.message.FavoriteMessage;
import com.lhamacorp.lhamachat.domain.message.Message;
import com.lhamacorp.lhamachat.domain.message.ReactMessage;
import com.lhamacorp.lhamachat.support.MongoTestDatabase;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static com.lhamacorp.lhamachat.domain.invitation.InvitationStatus.ACTIVE;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class MongoIndexesTest {

    private MongoTemplate mongo;
    private MongoIndexes indexes;

    @BeforeEach
    void setUp() {
        mongo = MongoTestDatabase.newTemplate("mongo-indexes-test");
        mongo.getDb().drop();
        indexes = new MongoIndexes(mongo);
    }

    private List<String> indexKeys(Class<?> entity) {
        List<String> keys = new ArrayList<>();
        mongo.getCollection(mongo.getCollectionName(entity)).listIndexes()
                .forEach(index -> keys.add(index.get("key", Document.class).toJson()));
        return keys;
    }

    private boolean isUnique(Class<?> entity, String keyJson) {
        for (Document index : mongo.getCollection(mongo.getCollectionName(entity)).listIndexes()) {
            if (index.get("key", Document.class).toJson().equals(keyJson)) {
                return Boolean.TRUE.equals(index.getBoolean("unique"));
            }
        }
        return false;
    }

    @Test
    void createsIndexesForTheRepositoryQueries() {
        indexes.ensureIndexes();

        assertTrue(indexKeys(Message.class).contains("{\"chatId\": 1, \"_id\": 1}"), indexKeys(Message.class).toString());
        assertTrue(indexKeys(Message.class).contains("{\"chatId\": 1, \"createdAt\": 1}"));
        assertTrue(indexKeys(ReactMessage.class).contains("{\"chatId\": 1, \"messageId\": 1, \"userId\": 1}"));
        assertTrue(indexKeys(ReactMessage.class).contains("{\"messageId\": 1, \"userId\": 1}"));
        assertTrue(indexKeys(FavoriteMessage.class).contains("{\"chatId\": 1, \"userId\": 1}"));
        assertTrue(indexKeys(FavoriteMessage.class).contains("{\"messageId\": 1, \"userId\": 1}"));
        assertTrue(isUnique(Invitation.class, "{\"code\": 1}"));
        assertTrue(indexKeys(Invitation.class).contains("{\"chatId\": 1, \"status\": 1}"));
        assertTrue(indexKeys(Chat.class).contains("{\"members\": 1}"));
        assertTrue(indexKeys(Image.class).contains("{\"chatId\": 1, \"messageId\": 1}"));
    }

    @Test
    void runningTwiceIsHarmless() {
        indexes.ensureIndexes();
        assertDoesNotThrow(indexes::ensureIndexes);
    }

    @Test
    void failingIndexIsLoggedAndTheRestAreStillCreated() {
        Instant now = Instant.now();
        mongo.save(new Invitation("i1", "SAMECODE", "c1", "owner", now, ACTIVE, null));
        mongo.save(new Invitation("i2", "SAMECODE", "c2", "owner", now, ACTIVE, null));

        assertDoesNotThrow(indexes::ensureIndexes);

        assertFalse(isUnique(Invitation.class, "{\"code\": 1}"));
        assertTrue(indexKeys(Invitation.class).contains("{\"chatId\": 1, \"status\": 1}"));
        assertTrue(indexKeys(Chat.class).contains("{\"members\": 1}"));
    }

    @Test
    void messagePageQueryUsesTheIndex() {
        indexes.ensureIndexes();
        mongo.save(new Message("01A", "c1", "u1", "enc", Instant.now()));

        Document plan = mongo.getCollection("messages")
                .find(new Document("chatId", "c1").append("_id", new Document("$lt", "01Z")))
                .sort(new Document("_id", -1))
                .limit(51)
                .explain();

        assertTrue(plan.toJson().contains("\"indexName\": \"chatId_1__id_1\""), plan.toJson());
    }
}
