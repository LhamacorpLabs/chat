package com.lhamacorp.lhamachat.service.image;

import com.lhamacorp.lhamachat.config.MongoIndexes;
import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.image.Image;
import com.lhamacorp.lhamachat.exception.ForbiddenException;
import com.lhamacorp.lhamachat.exception.NotFoundException;
import com.lhamacorp.lhamachat.repository.image.ImageRepository;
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

import java.time.Duration;
import java.util.Optional;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@Testcontainers(disabledWithoutDocker = true)
class ImageAccessTest {

    private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);
    private static final byte[] CONTENT = {1, 2, 3, 4};
    private static final String CHAT = "chat-1";

    private final ChatService chatService = mock(ChatService.class);
    private final EncryptionService encryption = new EncryptionService(KEY);
    private final ImageCipher cipher = new ImageCipher(encryption);

    private MongoTemplate mongo;
    private ImageRepository images;
    private ImageService service;

    @BeforeEach
    void setUp() {
        mongo = MongoTestDatabase.newTemplate("image-access-test");
        mongo.dropCollection(Image.class);
        MongoRepositoryFactory factory = new MongoRepositoryFactory(mongo);
        images = factory.getRepository(ImageRepository.class,
                org.springframework.data.repository.core.support.RepositoryComposition.RepositoryFragments
                        .just(new com.lhamacorp.lhamachat.repository.image.ImageRepositoryCustomImpl(mongo)));

        ImageProcessor processor = mock(ImageProcessor.class);
        when(processor.process(any())).thenReturn(new ImageProcessor.Processed(CONTENT, "image/png"));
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
        return service.upload(new MockMultipartFile("file", "a.png", "image/png", new byte[]{1}));
    }

    @Test
    void unlinkedImageIsOnlyForItsUploader() {
        String id = upload("alice");

        assertArrayEquals(CONTENT, service.get(id).content());
        actingAs("bob");
        assertThrows(NotFoundException.class, () -> service.get(id));
    }

    @Test
    void contentIsStoredEncrypted() {
        String id = upload("alice");

        Image stored = images.findById(id).orElseThrow();
        assertFalse(Arrays.equals(CONTENT, stored.content()));
        assertArrayEquals(CONTENT, cipher.decrypt(stored.content(), id));
    }

    @Test
    void linkedImageFollowsChatMembership() {
        String id = upload("alice");
        service.attach("hi\nimage:" + id, CHAT, "m1", "alice");

        actingAs("bob");
        assertArrayEquals(CONTENT, service.get(id).content());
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
    void onlyImagesWithoutAMessageExpire() {
        new MongoIndexes(mongo).ensureIndexes();
        String unused = upload("alice");
        String used = upload("alice");
        service.attach("image:" + used, CHAT, "m1", "alice");

        assertNotNull(images.findById(unused).orElseThrow().unusedSince());
        assertNull(images.findById(used).orElseThrow().unusedSince());
        assertTrue(mongo.indexOps(Image.class).getIndexInfo().stream()
                .anyMatch(index -> index.isIndexForFields(List.of("unusedSince"))
                        && index.getExpireAfter().equals(Optional.of(Duration.ofDays(1)))));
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

}
