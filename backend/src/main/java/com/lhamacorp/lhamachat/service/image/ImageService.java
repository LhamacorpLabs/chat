package com.lhamacorp.lhamachat.service.image;

import com.github.f4b6a3.ulid.Ulid;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.image.Image;
import com.lhamacorp.lhamachat.exception.NotFoundException;
import com.lhamacorp.lhamachat.repository.image.ImageRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.Map;

import static com.github.f4b6a3.ulid.UlidCreator.getUlid;
import static java.time.Instant.now;

@Service
public class ImageService {

    private final ImageProcessor processor;
    private final ImageRepository repository;

    public ImageService(ImageProcessor processor, ImageRepository repository) {
        this.processor = processor;
        this.repository = repository;
    }

    @Cacheable(value = "image", key = "#id")
    public Image get(String id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Image not found"));
    }

    public Image upload(MultipartFile content) {
        String imageBase64 = processor.validateAndProcess(content);
        Ulid id = getUlid();
        Instant now = now();

        Map<String, String> metadata = Map.of(
                "ContentType", orDefault(content.getContentType(), "application/octet-stream"),
                "filename", orDefault(content.getOriginalFilename(), "image"),
                "size", String.valueOf(content.getSize())
        );

        return repository.save(new Image(id.toString(), imageBase64, metadata, UserContextHolder.get().id(), now));
    }

    private static String orDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

}
