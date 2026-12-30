package com.lhamacorp.lhamachat.service.message;

import com.lhamacorp.lhamachat.api.message.dto.ChangesResponse;
import com.lhamacorp.lhamachat.api.message.dto.MessageResponse;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.chat.Chat;
import com.lhamacorp.lhamachat.domain.chat.Member;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.exception.ConflictException;
import com.lhamacorp.lhamachat.exception.ForbiddenException;
import com.lhamacorp.lhamachat.exception.NotFoundException;
import com.lhamacorp.lhamachat.repository.chat.ChatRepository;
import com.lhamacorp.lhamachat.repository.chat.ChatRepositoryCustom;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import com.lhamacorp.lhamachat.service.image.ImageService;
import com.lhamacorp.lhamachat.support.MongoTestDatabase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.repository.support.MongoRepositoryFactory;
import org.springframework.data.repository.core.support.RepositoryComposition.RepositoryFragments;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

import static com.lhamacorp.lhamachat.domain.message.ReactionType.LIKE;
import static com.lhamacorp.lhamachat.domain.message.ReactionType.LOVE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Two backends on one MongoDB. They share nothing else, as if they ran on different machines. */
@Testcontainers(disabledWithoutDocker = true)
class MessageServiceTest {

    private static final String DATABASE = "message-service-test";
    private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);
    private static final String CHAT = "c1";
    private static final int MEMBERS = 20;

    private final ImageService images = mock(ImageService.class);

    private MongoTemplate mongo;
    private ChatService chats1;
    private MessageService backend1;
    private MessageService backend2;

    @BeforeEach
    void setUp() {
        mongo = MongoTestDatabase.newTemplate(DATABASE);
        mongo.getDb().drop();
        List<Member> members = IntStream.range(0, MEMBERS).mapToObj(i -> new Member("u" + i, "user" + i)).toList();
        Instant now = Instant.now();
        mongo.save(new Chat(CHAT, "Chat", members, "u0", now, now, null, 0L));
        mongo.save(new Chat("c2", "Other", members, "u0", now, now, null, 0L));

        chats1 = spy(chatService(mongo));
        backend1 = backend(mongo, chats1);
        MongoTemplate other = MongoTestDatabase.newTemplate(DATABASE);
        backend2 = backend(other, chatService(other));
        actingAs("u0");
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    private static ChatService chatService(MongoTemplate mongo) {
        ChatRepository repository = new MongoRepositoryFactory(mongo).getRepository(ChatRepository.class,
                RepositoryFragments.just(chatFragment(mongo)));
        return new ChatService(repository, new ChatLog(mongo), null, null, null, null);
    }

    // The implementation is only visible in its own package.
    private static ChatRepositoryCustom chatFragment(MongoTemplate mongo) {
        try {
            var constructor = Class.forName(ChatRepositoryCustom.class.getName() + "Impl").getDeclaredConstructor(MongoTemplate.class);
            constructor.setAccessible(true);
            return (ChatRepositoryCustom) constructor.newInstance(mongo);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private MessageService backend(MongoTemplate mongo, ChatService chats) {
        return new MessageService(new ChatLog(mongo), chats,
                new MessageDecryptionService(new EncryptionService(KEY)), images);
    }

    private static void actingAs(String userId) {
        UserContextHolder.set(new UserContext(userId, userId, List.of()));
    }

    private static String newId() {
        return java.util.UUID.randomUUID().toString();
    }

    private static MessageResponse send(MessageService backend, String text) {
        return backend.send(CHAT, newId(), text).message();
    }

    private Chat chat() {
        return mongo.findById(CHAT, Chat.class);
    }

    private static List<String> texts(List<MessageResponse> messages) {
        return messages.stream().sorted(Comparator.comparingLong(MessageResponse::n)).map(MessageResponse::message).toList();
    }

    /** Runs all of them at the same moment, each on its own thread. */
    private static <T> List<T> atOnce(List<Callable<T>> tasks) throws Exception {
        CyclicBarrier start = new CyclicBarrier(tasks.size());
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<T>> futures = tasks.stream().map(task -> executor.submit(() -> {
                start.await();
                return task.call();
            })).toList();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }

    @Test
    void numbersMessagesInTheOrderTheyAreSentOnAnyBackend() {
        assertEquals(1, send(backend1, "one").n());
        assertEquals(2, send(backend2, "two").n());
        MessageResponse three = send(backend1, "three");

        assertEquals(3, three.n());
        assertEquals(3, three.version());
        assertEquals("user0", three.username());
        assertEquals(List.of("one", "two", "three"), texts(backend2.page(CHAT, 50, null).messages()));
        assertEquals(3, chat().version());
        assertEquals(three.createdAt(), chat().lastMessageAt());
    }

    @Test
    void manyPeopleSendingAtOnceOnTwoBackends() throws Exception {
        int each = 10;
        List<Callable<List<MessageResponse>>> people = IntStream.range(0, MEMBERS).<Callable<List<MessageResponse>>>mapToObj(person -> () -> {
            actingAs("u" + person);
            MessageService backend = person % 2 == 0 ? backend1 : backend2;
            return IntStream.range(0, each).mapToObj(i -> send(backend, person + ":" + i)).toList();
        }).toList();

        List<List<MessageResponse>> sent = atOnce(people);

        List<Long> numbers = sent.stream().flatMap(List::stream).map(MessageResponse::n).sorted().toList();
        assertEquals(LongStream.rangeClosed(1, MEMBERS * each).boxed().toList(), numbers);
        // Everyone's own messages stay in the order they sent them.
        sent.forEach(own -> assertEquals(own, own.stream().sorted(Comparator.comparingLong(MessageResponse::n)).toList()));
        assertEquals(MEMBERS * each, chat().version());
    }

    @Test
    void repeatedMessageIsSavedOnce() throws Exception {
        String id = newId();
        List<Callable<MessageService.Sent>> repeats = IntStream.range(0, 8).<Callable<MessageService.Sent>>mapToObj(i -> () -> {
            actingAs("u0");
            return (i % 2 == 0 ? backend1 : backend2).send(CHAT, id, "hello");
        }).toList();

        List<MessageService.Sent> answers = atOnce(repeats);

        assertEquals(1, answers.stream().filter(MessageService.Sent::isNew).count());
        assertTrue(answers.stream().allMatch(sent -> sent.message().n() == 1 && sent.message().message().equals("hello")));
        assertEquals(1, backend1.page(CHAT, 50, null).messages().size());
    }

    @Test
    void retryOnAnotherBackendCompletesAMessageTheFirstOneDiedOn() {
        doThrow(new IllegalStateException("died")).when(chats1).advance(anyString(), anyLong(), any());
        String id = newId();
        assertThrows(IllegalStateException.class, () -> backend1.send(CHAT, id, "hello"));
        assertEquals(0, chat().version());

        MessageService.Sent sent = backend2.send(CHAT, id, "hello");

        assertFalse(sent.isNew());
        assertEquals(1, sent.message().n());
        assertEquals(1, chat().version());
        assertEquals(sent.message().createdAt(), chat().lastMessageAt());
        // Not the number of someone else's later message, which the client would then never fetch.
        send(backend2, "later");
        assertEquals(1, backend2.send(CHAT, id, "hello").message().version());
        verify(images, times(3)).attach("hello", CHAT, id, "u0");
    }

    @Test
    void idOfSomeoneElsesMessageOrAnotherChatIsRefused() {
        String id = newId();
        backend1.send(CHAT, id, "mine");

        assertThrows(ConflictException.class, () -> backend1.send("c2", id, "mine"));
        actingAs("u1");
        assertThrows(ConflictException.class, () -> backend1.send(CHAT, id, "theirs"));
        assertEquals("mine", backend1.get(CHAT, id).message());
    }

    @Test
    void changesAreEverythingAfterANumber() {
        MessageResponse one = send(backend1, "one");
        send(backend1, "two");
        send(backend1, "three");
        assertEquals(List.of("two", "three"), texts(backend2.changes(CHAT, 1).messages()));

        backend2.delete(CHAT, one.id());
        ChangesResponse changes = backend1.changes(CHAT, 3);

        assertEquals(List.of("[deleted message]"), texts(changes.messages()));
        assertEquals(1, changes.messages().getFirst().n());
        assertEquals(4, changes.version());
        assertFalse(changes.tooMany());
        assertEquals(List.of(), backend1.changes(CHAT, 4).messages());
    }

    @Test
    void tooManyChangesOrAnUnknownNumberMeansStartingOver() {
        MessageResponse message = send(backend1, "one");
        for (int i = 0; i < MessageService.MAX_CHANGES; i++) {
            backend1.react(CHAT, message.id(), "LIKE");
        }

        assertTrue(backend1.changes(CHAT, 0).tooMany());
        assertFalse(backend1.changes(CHAT, 1).tooMany());
        assertTrue(backend1.changes(CHAT, 9999).tooMany());
    }

    @Test
    void aDeletedMessageIsGoneOnTheOtherBackendToo() {
        MessageResponse message = send(backend1, "secret");
        assertEquals("secret", backend2.get(CHAT, message.id()).message());

        backend1.delete(CHAT, message.id());

        assertEquals("[deleted message]", backend2.get(CHAT, message.id()).message());
        verify(images).deleteForMessage(CHAT, message.id());
    }

    @Test
    void deletesAndReactionsDontCountAsMessages() {
        MessageResponse message = send(backend1, "one");
        backend1.react(CHAT, message.id(), "LIKE");
        backend1.delete(CHAT, message.id());

        assertEquals(3, chat().version());
        assertEquals(message.createdAt(), chat().lastMessageAt());
    }

    @Test
    void everyoneHasOneReaction() {
        String id = send(backend1, "one").id();
        backend1.react(CHAT, id, "LIKE");
        actingAs("u1");
        backend2.react(CHAT, id, "LIKE");
        assertEquals(Map.of("u0", LIKE, "u1", LOVE), backend2.react(CHAT, id, "LOVE").reactions());
        assertEquals(Map.of("u0", LIKE), backend1.react(CHAT, id, null).reactions());
        assertThrows(BadRequestException.class, () -> backend1.react(CHAT, id, "NOPE"));
    }

    // A client that keeps the copy with the highest version must end up with the saved state,
    // whatever order the copies arrive in.
    @Test
    void theHighestVersionIsTheFinalStateWhenEveryoneReactsAtOnce() throws Exception {
        String id = send(backend1, "one").id();
        List<Callable<MessageResponse>> people = new ArrayList<>();
        for (int i = 0; i < MEMBERS; i++) {
            int person = i;
            people.add(() -> {
                actingAs("u" + person);
                MessageService backend = person % 2 == 0 ? backend1 : backend2;
                return person == 0 ? backend.delete(CHAT, id) : backend.react(CHAT, id, "LIKE");
            });
        }

        List<MessageResponse> copies = atOnce(people);

        assertEquals(MEMBERS, new HashSet<>(copies.stream().map(MessageResponse::version).toList()).size());
        MessageResponse last = copies.stream().max(Comparator.comparingLong(MessageResponse::version)).orElseThrow();
        assertEquals("[deleted message]", last.message());
        assertEquals(MEMBERS - 1, last.reactions().size());
        assertEquals(backend1.get(CHAT, id), last);
    }

    // A device without live delivery: it only looks at the chat's version and asks for changes.
    @Test
    void aDeviceThatOnlyPollsNeverMissesAnything() throws Exception {
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            int person = i;
            tasks.add(() -> {
                actingAs("u" + person);
                MessageService backend = person % 2 == 0 ? backend1 : backend2;
                for (int k = 0; k < 15; k++) {
                    MessageResponse message = send(backend, person + ":" + k);
                    if (k % 3 == 0) {
                        backend.react(CHAT, message.id(), "LIKE");
                    }
                }
                return null;
            });
        }
        Map<String, MessageResponse> device = new HashMap<>();
        tasks.add(() -> {
            actingAs("u9");
            long position = 0;
            while (position < 6 * 20) {
                if (chat().version() > position) {
                    ChangesResponse changes = backend1.changes(CHAT, position);
                    assertFalse(changes.tooMany());
                    changes.messages().forEach(message -> device.put(message.id(), message));
                    position = changes.version();
                }
            }
            return null;
        });

        atOnce(tasks);

        List<MessageResponse> saved = backend2.page(CHAT, 100, null).messages();
        assertEquals(90, saved.size());
        assertEquals(texts(saved), texts(List.copyOf(device.values())));
        saved.forEach(message -> assertEquals(message.reactions(), device.get(message.id()).reactions()));
    }

    @Test
    void pagesBackwardsPastDeletesAndReactions() {
        for (int i = 1; i <= 5; i++) {
            String id = send(backend1, "m" + i).id();
            backend1.react(CHAT, id, "LIKE");
        }

        var newest = backend1.page(CHAT, 2, null);
        assertEquals(List.of("m4", "m5"), texts(newest.messages()));
        assertTrue(newest.hasMore());
        assertEquals(10, newest.version());

        var rest = backend1.page(CHAT, 3, newest.messages().getLast().n());
        assertEquals(List.of("m1", "m2", "m3"), texts(rest.messages()));
        assertFalse(rest.hasMore());
    }

    @Test
    void messagesOfAnotherChatOrUserCantBeChanged() {
        String id = send(backend1, "one").id();

        assertThrows(NotFoundException.class, () -> backend1.get("c2", id));
        assertThrows(NotFoundException.class, () -> backend1.react("c2", id, "LIKE"));
        assertThrows(NotFoundException.class, () -> backend1.delete("c2", id));
        actingAs("u1");
        assertThrows(NotFoundException.class, () -> backend1.delete(CHAT, id));
        assertEquals(1, backend1.get(CHAT, id).version());
    }

    @Test
    void onlyMembersCanUseAChat() {
        String id = send(backend1, "one").id();
        actingAs("stranger");

        assertThrows(ForbiddenException.class, () -> send(backend1, "hi"));
        assertThrows(ForbiddenException.class, () -> backend1.get(CHAT, id));
        assertThrows(ForbiddenException.class, () -> backend1.page(CHAT, 50, null));
        assertThrows(ForbiddenException.class, () -> backend1.changes(CHAT, 0));
        assertThrows(ForbiddenException.class, () -> backend1.react(CHAT, id, "LIKE"));
    }

    @Test
    void rejectsInvalidInput() {
        assertThrows(BadRequestException.class, () -> backend1.send(CHAT, null, "hi"));
        assertThrows(BadRequestException.class, () -> backend1.send(CHAT, "not-a-uuid", "hi"));
        assertThrows(BadRequestException.class, () -> backend1.send(CHAT, newId(), " "));
        assertThrows(BadRequestException.class, () -> backend1.send(CHAT, newId(), "a".repeat(10_001)));
        assertThrows(BadRequestException.class, () -> backend1.page(CHAT, 0, null));
    }

    @Test
    void deletingAChatRemovesItsWholeLog() {
        String id = send(backend1, "one").id();
        backend1.react(CHAT, id, "LIKE");
        String other = backend1.send("c2", newId(), "stays").message().id();

        new ChatLog(mongo).deleteChat(CHAT);

        assertEquals(1, mongo.getCollection("chat_log").countDocuments());
        assertEquals("stays", backend1.get("c2", other).message());
    }

    @Test
    void readingUsesTheIndex() {
        for (var sort : List.of(1, -1)) {
            var plan = mongo.getCollection("chat_log")
                    .find(new org.bson.Document("chatId", CHAT).append("n", new org.bson.Document("$gt", 1)))
                    .sort(new org.bson.Document("n", sort)).limit(51).explain();
            assertTrue(plan.toJson().contains("\"indexName\": \"chatId_1_n_1\""), plan.toJson());
        }
    }
}
