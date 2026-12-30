package com.lhamacorp.lhamachat.api.image;

import com.lhamacorp.lhamachat.domain.image.Image;
import com.lhamacorp.lhamachat.service.image.ImageService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

class ImageControllerTest {

    private final ImageService service = mock(ImageService.class);
    private final MockMvc mvc = standaloneSetup(new ImageController(service)).build();

    @Test
    void answersWithTheImageItself() throws Exception {
        byte[] bytes = {1, 2, 3};
        when(service.get("i1")).thenReturn(new Image("i1", bytes, "image/gif", "férias; 1.gif", "u1", Instant.now(), null, "c1", "m1", true));

        mvc.perform(get("/api/images/i1"))
                .andExpect(content().bytes(bytes))
                .andExpect(content().contentType("image/gif"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("filename*=UTF-8''f%C3%A9rias%3B%201.gif")));
    }
}
