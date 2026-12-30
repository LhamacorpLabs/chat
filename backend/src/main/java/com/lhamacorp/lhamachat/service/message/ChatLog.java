package com.lhamacorp.lhamachat.service.message;

import com.lhamacorp.lhamachat.domain.message.ChatEntry;
import com.lhamacorp.lhamachat.domain.message.Message;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongFunction;

import static org.springframework.data.domain.Sort.Direction.ASC;
import static org.springframework.data.domain.Sort.Direction.DESC;
import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/**
 * Everything that happened in each chat, numbered 1, 2, 3... Any number of backends can add to it:
 * an entry takes the number after the last one, and the unique index turns away all but one of those
 * that pick the same. So a number is visible exactly when its entry is saved, and there are no gaps.
 */
@Component
public class ChatLog {

    private static final int MAX_ATTEMPTS = 100;
    private static final int MAX_WAIT_MS = 50;

    private final MongoTemplate mongo;

    // The numbering is only right with this index, so the app must not start without it.
    public ChatLog(MongoTemplate mongo) {
        this.mongo = mongo;
        mongo.indexOps(ChatEntry.class).createIndex(new Index().on("chatId", ASC).on("n", ASC).unique());
    }

    /** The number of the chat's last entry, or 0. */
    public long last(String chatId) {
        Query last = query(where("chatId").is(chatId)).with(Sort.by(DESC, "n"));
        last.fields().include("n");
        ChatEntry entry = mongo.findOne(last, ChatEntry.class);
        return entry == null ? 0 : entry.n();
    }

    /** Adds the message under the next number. Empty if one with its id is already saved. */
    public Optional<Message> add(Message message) {
        return append(message.chatId(), n -> new Message(message.id(), message.chatId(), n, message.userId(),
                message.message(), message.reactions(), message.createdAt()), message.id());
    }

    /**
     * Changes a message, then says so in the log. Returns the number of that entry, or empty if there
     * is no such message. If this stops half way, repeating the change completes it.
     */
    public Optional<Long> change(String chatId, String messageId, Update update) {
        Query message = query(where("_id").is(messageId).and("chatId").is(chatId).and("changes").is(null));
        if (mongo.updateFirst(message, update, Message.class).getMatchedCount() == 0) {
            return Optional.empty();
        }
        return append(chatId, n -> new ChatEntry(null, chatId, n, messageId), null).map(ChatEntry::n);
    }

    public Optional<Message> find(String messageId) {
        return Optional.ofNullable(mongo.findOne(query(where("_id").is(messageId).and("changes").is(null)), Message.class));
    }

    public List<Message> findAll(Collection<String> messageIds) {
        return messageIds.isEmpty() ? List.of() : mongo.find(query(where("_id").in(messageIds)), Message.class);
    }

    /** The entries numbered {@code after} (exclusive) to {@code upTo}, in order. */
    public List<ChatEntry> entries(String chatId, long after, long upTo, int limit) {
        Query entries = query(where("chatId").is(chatId).and("n").gt(after).lte(upTo))
                .with(Sort.by(ASC, "n"))
                .limit(limit);
        entries.fields().include("chatId", "n", "changes");
        return mongo.find(entries, ChatEntry.class);
    }

    /** The messages before this number, newest first, or the newest ones if it is null. */
    public List<Message> messagesBefore(String chatId, Long before, int limit) {
        Criteria inChat = where("chatId").is(chatId).and("changes").is(null);
        if (before != null) {
            inChat = inChat.and("n").lt(before);
        }
        return mongo.find(query(inChat).with(Sort.by(DESC, "n")).limit(limit), Message.class);
    }

    public void deleteChat(String chatId) {
        mongo.remove(query(where("chatId").is(chatId)), ChatEntry.class);
    }

    private <T> Optional<T> append(String chatId, LongFunction<T> entry, String messageId) {
        for (int attempt = 1; ; attempt++) {
            try {
                return Optional.of(mongo.insert(entry.apply(last(chatId) + 1)));
            } catch (DuplicateKeyException e) {
                if (messageId != null && mongo.exists(query(where("_id").is(messageId)), ChatEntry.class)) {
                    return Optional.empty();
                }
                if (attempt == MAX_ATTEMPTS) {
                    throw e;
                }
                // Someone else took the number. Wait a little, so that a crowd spreads out.
                pause(ThreadLocalRandom.current().nextInt(Math.min(MAX_WAIT_MS, attempt * 3) + 1));
            }
        }
    }

    private static void pause(int millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while saving", e);
        }
    }

}
