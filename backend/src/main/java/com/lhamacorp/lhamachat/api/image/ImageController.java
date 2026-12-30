package com.lhamacorp.lhamachat.api.image;

import com.lhamacorp.lhamachat.domain.image.Image;
import com.lhamacorp.lhamachat.service.image.ImageService;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import static java.nio.charset.StandardCharsets.UTF_8;

@RestController
@RequestMapping("api/images")
public class ImageController {

    private final ImageService service;

    public ImageController(ImageService service) {
        this.service = service;
    }

    public record UploadedImage(String id) {
    }

    @GetMapping("{id}")
    public ResponseEntity<byte[]> get(@PathVariable String id) {
        Image image = service.get(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.contentType()))
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(image.filename(), UTF_8).build().toString())
                .body(image.content());
    }

    @PostMapping
    public UploadedImage upload(@RequestPart(value = "file") MultipartFile content) {
        return new UploadedImage(service.upload(content));
    }

}
