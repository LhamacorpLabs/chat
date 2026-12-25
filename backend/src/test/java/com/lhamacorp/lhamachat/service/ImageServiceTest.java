package com.lhamacorp.lhamachat.service;

import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.image.Image;
import com.lhamacorp.lhamachat.repository.image.ImageRepository;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import com.lhamacorp.lhamachat.service.image.ImageCipher;
import com.lhamacorp.lhamachat.service.image.ImageProcessor;
import com.lhamacorp.lhamachat.service.message.EncryptionService;
import com.lhamacorp.lhamachat.service.image.ImageService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.mock.web.MockMultipartFile;

import static java.util.Collections.emptyList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ImageServiceTest {

    private final ImageProcessor processor = mock(ImageProcessor.class);
    private final ImageRepository repository = mock(ImageRepository.class);
    private final ImageService service = new ImageService(processor, repository,
            new ImageCipher(new EncryptionService("")), mock(ChatService.class), new ConcurrentMapCacheManager("image"));

    @Test
    void uploadWithoutFilenameOrContentTypeUsesDefaults() {
        MockMultipartFile file = new MockMultipartFile("file", null, null, new byte[]{1, 2, 3});
        when(processor.validateAndProcess(file)).thenReturn("base64");
        when(repository.save(any(Image.class))).thenAnswer(invocation -> invocation.getArgument(0));

        try (MockedStatic<UserContextHolder> mockedHolder = mockStatic(UserContextHolder.class)) {
            mockedHolder.when(UserContextHolder::get).thenReturn(new UserContext("user-1", "user", emptyList()));
            service.upload(file);
        }

        ArgumentCaptor<Image> saved = ArgumentCaptor.forClass(Image.class);
        verify(repository).save(saved.capture());
        assertEquals("image", saved.getValue().metadata().get("filename"));
        assertEquals("application/octet-stream", saved.getValue().metadata().get("ContentType"));
    }
}
