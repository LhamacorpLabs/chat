package com.lhamacorp.lhamachat.service.image;

import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.image.Image;
import com.lhamacorp.lhamachat.exception.NotFoundException;
import com.lhamacorp.lhamachat.repository.image.ImageRepository;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import static com.github.f4b6a3.ulid.UlidCreator.getUlid;
import static java.time.Instant.now;

@Service
public class ImageService {

    private final ImageProcessor processor;
    private final ImageRepository repository;
    private final ImageCipher cipher;
    private final ChatService chatService;
    private final Cache cache;

    public ImageService(ImageProcessor processor,
                        ImageRepository repository,
                        ImageCipher cipher,
                        ChatService chatService,
                        CacheManager cacheManager) {
        this.processor = processor;
        this.repository = repository;
        this.cipher = cipher;
        this.chatService = chatService;
        this.cache = Objects.requireNonNull(cacheManager.getCache("image"));
    }

    /** Members of the image's chat may read it; an image no message references is its uploader's only. */
    public Image get(String id) {
        Image image = load(id);
        String userId = UserContextHolder.get().id();

        if (image.chatId() != null) {
            chatService.validateChatMembership(image.chatId(), userId);
        } else if (!userId.equals(image.createdBy())) {
            throw new NotFoundException("Image not found");
        }
        return image;
    }

    /** Returns the id of the stored image. */
    public String upload(MultipartFile file) {
        ImageProcessor.Processed image = processor.process(file);
        String id = getUlid().toString();
        Instant now = now();

        boolean encrypt = cipher.isEnabled();
        byte[] stored = encrypt ? cipher.encrypt(image.content(), id) : image.content();
        repository.save(new Image(id, stored, image.contentType(), orDefault(file.getOriginalFilename(), "image"),
                UserContextHolder.get().id(), now, now, null, null, encrypt));
        return id;
    }

    /** Links the images a message references to it. Only the sender's own, not yet linked, images qualify. */
    public void attach(String content, String chatId, String messageId, String userId) {
        ImageReferences.in(content).forEach(imageId -> repository.attach(imageId, chatId, messageId, userId));
    }

    public void deleteForMessage(String chatId, String messageId) {
        List<Image> images = repository.findByChatIdAndMessageId(chatId, messageId);
        if (images.isEmpty()) {
            return;
        }
        repository.deleteAll(images);
        images.forEach(image -> cache.evict(image.id()));
    }

    // Only linked images are cached: an unlinked one can still change, also on another instance.
    private Image load(String id) {
        Image cached = cache.get(id, Image.class);
        if (cached != null) {
            return cached;
        }

        Image image = repository.findById(id).orElseThrow(() -> new NotFoundException("Image not found"));
        if (image.encrypted()) {
            image = image.withContent(cipher.decrypt(image.content(), image.id()));
        }
        if (image.chatId() != null) {
            cache.put(id, image);
        }
        return image;
    }

    private static String orDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

}
