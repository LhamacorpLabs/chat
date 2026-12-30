package com.lhamacorp.lhamachat.repository.image;

import com.lhamacorp.lhamachat.domain.image.Image;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import static org.springframework.data.mongodb.core.query.Criteria.where;

public class ImageRepositoryCustomImpl implements ImageRepositoryCustom {

    private final MongoOperations mongo;

    public ImageRepositoryCustomImpl(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void attach(String imageId, String chatId, String messageId, String userId) {
        mongo.updateFirst(
                Query.query(where("_id").is(imageId).and("createdBy").is(userId).and("chatId").is(null)),
                new Update().set("chatId", chatId).set("messageId", messageId).unset("unusedSince"),
                Image.class);
    }

}
