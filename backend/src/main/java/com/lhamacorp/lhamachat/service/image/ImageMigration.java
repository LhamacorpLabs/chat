package com.lhamacorp.lhamachat.service.image;

import com.lhamacorp.lhamachat.domain.image.Image;
import com.lhamacorp.lhamachat.domain.message.Message;
import com.lhamacorp.lhamachat.repository.image.ImageRepository;
import com.lhamacorp.lhamachat.repository.message.MessageRepository;
import com.lhamacorp.lhamachat.service.message.EncryptionService;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Brings images stored before they were linked and encrypted up to date, at startup. Each image is
 * saved in one write, so an interrupted run is simply picked up by the next one.
 */
@Component
public class ImageMigration {

    private static final Logger log = LoggerFactory.getLogger(ImageMigration.class);

    private final ImageRepository imageRepository;
    private final MessageRepository messageRepository;
    private final EncryptionService encryptionService;
    private final ImageCipher cipher;

    public ImageMigration(ImageRepository imageRepository,
                          MessageRepository messageRepository,
                          EncryptionService encryptionService,
                          ImageCipher cipher) {
        this.imageRepository = imageRepository;
        this.messageRepository = messageRepository;
        this.encryptionService = encryptionService;
        this.cipher = cipher;
    }

    @EventListener(ApplicationReadyEvent.class)
    @SchedulerLock(name = "ImageMigration_migrate", lockAtMostFor = "PT30M")
    public void migrate() {
        List<Image> pending = cipher.isEnabled() ? imageRepository.findUnencrypted() : imageRepository.findNeverMigrated();
        if (pending.isEmpty()) {
            return;
        }

        log.info("Migrating {} images", pending.size());
        Map<String, Message> references = findReferences(pending);

        for (Image summary : pending) {
            try {
                imageRepository.findById(summary.id())
                        .ifPresent(image -> imageRepository.save(migrated(image, references.get(image.id()))));
            } catch (RuntimeException e) {
                log.error("Could not migrate image {}", summary.id(), e);
            }
        }
    }

    private Image migrated(Image image, Message reference) {
        String chatId = image.chatId();
        String messageId = image.messageId();
        if (chatId == null && reference != null) {
            chatId = reference.chatId();
            messageId = reference.id();
        }

        boolean encrypt = cipher.isEnabled() && !Boolean.TRUE.equals(image.encrypted());
        String content = encrypt ? cipher.encrypt(image.content(), image.id()) : image.content();

        return new Image(image.id(), content, image.metadata(), image.createdBy(), image.createdAt(),
                chatId, messageId, encrypt || Boolean.TRUE.equals(image.encrypted()));
    }

    // The first message in which the uploader referenced each image.
    private Map<String, Message> findReferences(List<Image> images) {
        Map<String, Image> wanted = images.stream().collect(Collectors.toMap(Image::id, Function.identity()));
        Map<String, Message> references = new HashMap<>();

        try (Stream<Message> messages = messageRepository.streamAllByOrderByIdAsc()) {
            messages.forEach(message -> {
                String content;
                try {
                    content = encryptionService.decryptMessage(message.message(), message.chatId());
                } catch (RuntimeException e) {
                    log.warn("Could not decrypt message {} while migrating images", message.id());
                    return;
                }
                for (String id : ImageReferences.in(content)) {
                    Image image = wanted.get(id);
                    if (image != null && (image.createdBy() == null || image.createdBy().equals(message.userId()))) {
                        references.putIfAbsent(id, message);
                    }
                }
            });
        }
        return references;
    }

}
