package com.lhamacorp.lhamachat.repository.chat;

import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import java.time.Instant;
import java.util.Optional;

import static org.springframework.data.mongodb.core.FindAndModifyOptions.options;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

// Single atomic updates, so concurrent joins and removals can't overwrite each other's member list.
class ChatRepositoryCustomImpl implements ChatRepositoryCustom {

    private final MongoTemplate mongo;

    ChatRepositoryCustomImpl(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @Override
    public Optional<Chat> addMember(String chatId, Member member, Instant updatedAt) {
        Query notYetMember = query(where("id").is(chatId).and("members.id").ne(member.id()));
        Update update = new Update().push("members", member).set("updatedAt", updatedAt);
        return Optional.ofNullable(mongo.findAndModify(notYetMember, update, options().returnNew(true), Chat.class));
    }

    @Override
    public Optional<Chat> removeMember(String chatId, String memberId, Instant updatedAt) {
        Update update = new Update()
                .pull("members", query(where("id").is(memberId)))
                .set("updatedAt", updatedAt);
        return Optional.ofNullable(mongo.findAndModify(query(where("id").is(chatId)), update, options().returnNew(true), Chat.class));
    }

    @Override
    public void advance(String chatId, long version, Instant lastMessageAt) {
        Update update = new Update().max("version", version);
        if (lastMessageAt != null) {
            update.max("lastMessageAt", lastMessageAt);
        }
        mongo.updateFirst(query(where("id").is(chatId)), update, Chat.class);
    }
}
