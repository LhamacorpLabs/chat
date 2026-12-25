package com.lhamacorp.lhamachat.service.image;

import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.image.Image;
import com.lhamacorp.lhamachat.domain.message.Message;
import com.lhamacorp.lhamachat.exception.ForbiddenException;
import com.lhamacorp.lhamachat.exception.NotFoundException;
import com.lhamacorp.lhamachat.repository.image.ImageRepository;
import com.lhamacorp.lhamachat.repository.message.MessageRepository;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import com.lhamacorp.lhamachat.service.message.EncryptionService;
import com.lhamacorp.lhamachat.support.MongoTestDatabase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.repository.support.MongoRepositoryFactory;
import org.springframework.mock.web.MockMultipartFile;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@Testcontainers(disabledWithoutDocker = true)
class ImageAccessTest {

    private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);
    private static final String CONTENT = Base64.getEncoder().encodeToString(new byte[]{1, 2, 3, 4});
    private static final String CHAT = "chat-1";

    private final ChatService chatService = mock(ChatService.class);
    private final EncryptionService encryption = new EncryptionService(KEY);
    private final ImageCipher cipher = new ImageCipher(encryption);

    private MongoTemplate mongo;
    private ImageRepository images;
    private MessageRepository messages;
    private ImageService service;

    @BeforeEach
    void setUp() {
        mongo = MongoTestDatabase.newTemplate("image-access-test");
        mongo.dropCollection(Image.class);
        mongo.dropCollection(Message.class);
        MongoRepositoryFactory factory = new MongoRepositoryFactory(mongo);
        images = factory.getRepository(ImageRepository.class,
                org.springframework.data.repository.core.support.RepositoryComposition.RepositoryFragments
                        .just(new com.lhamacorp.lhamachat.repository.image.ImageRepositoryCustomImpl(mongo)));
        messages = factory.getRepository(MessageRepository.class);

        ImageProcessor processor = mock(ImageProcessor.class);
        when(processor.validateAndProcess(any())).thenReturn(CONTENT);
        service = new ImageService(processor, images, cipher, chatService, new ConcurrentMapCacheManager("image"));

        doThrow(new ForbiddenException("no")).when(chatService).validateChatMembership(CHAT, "outsider");
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    private static void actingAs(String userId) {
        UserContextHolder.set(new UserContext(userId, userId, List.of()));
    }

    private String upload(String userId) {
        actingAs(userId);
        return service.upload(new MockMultipartFile("file", "a.png", "image/png", new byte[]{1})).id();
    }

    @Test
    void unlinkedImageIsOnlyForItsUploader() {
        String id = upload("alice");

        assertEquals(CONTENT, service.get(id).content());
        actingAs("bob");
        assertThrows(NotFoundException.class, () -> service.get(id));
    }

    @Test
    void contentIsStoredEncrypted() {
        String id = upload("alice");

        Image stored = images.findById(id).orElseThrow();
        assertNotEquals(CONTENT, stored.content());
        assertEquals(CONTENT, cipher.decrypt(stored.content(), id));
    }

    @Test
    void linkedImageFollowsChatMembership() {
        String id = upload("alice");
        service.attach("hi\nimage:" + id, CHAT, "m1", "alice");

        actingAs("bob");
        assertEquals(CONTENT, service.get(id).content());
        actingAs("outsider");
        assertThrows(ForbiddenException.class, () -> service.get(id));
    }

    @Test
    void onlyTheUploaderCanLinkAnImageAndOnlyOnce() {
        String id = upload("alice");

        service.attach("image:" + id, "other-chat", "m0", "mallory");
        assertNull(images.findById(id).orElseThrow().chatId());

        service.attach("image:" + id, CHAT, "m1", "alice");
        service.attach("image:" + id, "other-chat", "m2", "alice");
        assertEquals("m1", images.findById(id).orElseThrow().messageId());
    }

    @Test
    void deletingTheMessageDeletesItsImagesAlsoFromTheCache() {
        String id = upload("alice");
        service.attach("image:" + id, CHAT, "m1", "alice");
        service.get(id);

        service.deleteForMessage(CHAT, "m1");

        assertFalse(images.existsById(id));
        assertThrows(NotFoundException.class, () -> service.get(id));
    }

    @Test
    void migrationLinksAndEncryptsOlderImagesOnce() {
        Instant now = Instant.now();
        mongo.save(new Image("old", CONTENT, Map.of(), "alice", now, null, null, null));
        mongo.save(new Image("orphan", CONTENT, Map.of(), "alice", now, null, null, null));
        messages.save(new Message("m0", "other-chat", "mallory", encryption.encryptMessage("image:old", "other-chat"), now));
        messages.save(new Message("m1", CHAT, "alice", encryption.encryptMessage("image:old", CHAT), now));
        ImageMigration migration = new ImageMigration(images, messages, encryption, cipher);

        migration.migrate();
        String encrypted = images.findById("old").orElseThrow().content();
        migration.migrate();

        Image old = images.findById("old").orElseThrow();
        assertEquals(CHAT, old.chatId());
        assertEquals("m1", old.messageId());
        assertEquals(encrypted, old.content());
        assertEquals(CONTENT, cipher.decrypt(old.content(), "old"));
        assertNull(images.findById("orphan").orElseThrow().chatId());
        assertEquals(Boolean.TRUE, images.findById("orphan").orElseThrow().encrypted());
    }

    @Test
    void migrationWithoutAMasterKeyLinksButDoesNotEncrypt() {
        mongo.save(new Image("old", CONTENT, Map.of(), "alice", Instant.now(), null, null, null));
        EncryptionService unconfigured = new EncryptionService("");

        new ImageMigration(images, messages, unconfigured, new ImageCipher(unconfigured)).migrate();

        Image old = images.findById("old").orElseThrow();
        assertEquals(CONTENT, old.content());
        assertEquals(Boolean.FALSE, old.encrypted());
    }

}
