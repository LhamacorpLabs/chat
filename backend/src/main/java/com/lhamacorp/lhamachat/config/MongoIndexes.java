package com.lhamacorp.lhamachat.config;

import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.image.Image;
import com.lhamacorp.lhamachat.domain.invitation.Invitation;
import com.lhamacorp.lhamachat.domain.message.FavoriteMessage;
import com.lhamacorp.lhamachat.domain.message.Message;
import com.lhamacorp.lhamachat.domain.message.ReactMessage;
import com.lhamacorp.lhamachat.domain.presence.ActiveDevice;
import com.lhamacorp.lhamachat.domain.presence.ReadPosition;
import com.lhamacorp.lhamachat.domain.push.PushSubscription;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.stereotype.Component;

import java.time.Duration;

import static org.springframework.data.domain.Sort.Direction.ASC;

// Created once the app is up, and each failure is only logged, so an index problem
// can never stop the backend from starting. createIndex is a no-op for existing indexes.
@Component
public class MongoIndexes {

    private static final Logger log = LoggerFactory.getLogger(MongoIndexes.class);

    private final MongoTemplate mongo;

    public MongoIndexes(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ensureIndexes() {
        ensure(Message.class, new Index().on("chatId", ASC).on("id", ASC));
        // Timestamp cursors from older desktop clients.
        ensure(Message.class, new Index().on("chatId", ASC).on("createdAt", ASC));

        ensure(ReactMessage.class, new Index().on("chatId", ASC).on("messageId", ASC).on("userId", ASC));
        ensure(ReactMessage.class, new Index().on("messageId", ASC).on("userId", ASC));

        ensure(FavoriteMessage.class, new Index().on("chatId", ASC).on("userId", ASC));
        ensure(FavoriteMessage.class, new Index().on("messageId", ASC).on("userId", ASC));

        ensure(Invitation.class, new Index().on("code", ASC).unique());
        ensure(Invitation.class, new Index().on("chatId", ASC).on("status", ASC));

        ensure(Image.class, new Index().on("chatId", ASC).on("messageId", ASC));

        ensure(PushSubscription.class, new Index().on("userId", ASC));

        ensure(ReadPosition.class, new Index().on("chatId", ASC));
        ensure(ActiveDevice.class, new Index().on("userId", ASC));
        // Devices that stopped sending heartbeats without saying so are cleared out.
        ensure(ActiveDevice.class, new Index().on("activeAt", ASC).expire(Duration.ofHours(1)));

        ensure(Chat.class, new Index().on("members", ASC));
    }

    private void ensure(Class<?> entity, Index index) {
        try {
            mongo.indexOps(entity).createIndex(index);
        } catch (RuntimeException e) {
            log.warn("Could not create index {} on {}: {}", index.getIndexKeys().toJson(),
                    mongo.getCollectionName(entity), e.getMessage());
        }
    }
}
