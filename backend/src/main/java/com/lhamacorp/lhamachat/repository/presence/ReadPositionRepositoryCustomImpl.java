package com.lhamacorp.lhamachat.repository.presence;

import com.lhamacorp.lhamachat.domain.presence.ReadPosition;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;

import java.time.Instant;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

class ReadPositionRepositoryCustomImpl implements ReadPositionRepositoryCustom {

    private final MongoTemplate mongo;

    ReadPositionRepositoryCustomImpl(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    // $max, so reports arriving out of order can't move the position back.
    @Override
    public void advance(String chatId, String userId, Instant lastReadAt) {
        mongo.upsert(query(where("id").is(ReadPosition.id(chatId, userId))),
                new Update()
                        .setOnInsert("chatId", chatId)
                        .setOnInsert("userId", userId)
                        .max("lastReadAt", lastReadAt),
                ReadPosition.class);
    }
}
