package com.lhamacorp.lhamachat.repository.invitation;

import com.lhamacorp.lhamachat.domain.invitation.Invitation;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;

import java.util.Optional;

import static com.lhamacorp.lhamachat.domain.invitation.InvitationStatus.ACTIVE;
import static com.lhamacorp.lhamachat.domain.invitation.InvitationStatus.USED;
import static org.springframework.data.mongodb.core.FindAndModifyOptions.options;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

class InvitationRepositoryCustomImpl implements InvitationRepositoryCustom {

    private final MongoTemplate mongo;

    InvitationRepositoryCustomImpl(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    // Atomic, so a single-use code can only be redeemed once.
    @Override
    public Optional<Invitation> claim(String code, String userId) {
        return Optional.ofNullable(mongo.findAndModify(
                query(where("code").is(code).and("status").is(ACTIVE)),
                new Update().set("status", USED).set("usedBy", userId),
                options().returnNew(true),
                Invitation.class));
    }
}
