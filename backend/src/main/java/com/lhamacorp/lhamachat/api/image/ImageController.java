package com.lhamacorp.lhamachat.api.image;

import com.lhamacorp.lhamachat.domain.image.Image;
import com.lhamacorp.lhamachat.service.image.ImageService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import static com.lhamacorp.lhamachat.context.UserContextHolder.isValid;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.http.ResponseEntity.ok;
import static org.springframework.http.ResponseEntity.status;

@RestController
@RequestMapping("api/images")
@CrossOrigin
public class ImageController {

    private final ImageService service;

    public ImageController(ImageService service) {
        this.service = service;
    }

    @GetMapping("{id}")
    public ResponseEntity<Image> get(@PathVariable String id) {
        return isValid()
                ? ok(service.get(id))
                : status(UNAUTHORIZED).build();
    }

    @PostMapping
    public ResponseEntity<Image> upload(@RequestPart(value = "file") MultipartFile content) {
        return isValid()
                ? ok(service.upload(content))
                : status(UNAUTHORIZED).build();
    }

}