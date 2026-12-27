package com.lhamacorp.lhamachat.service.push;

import com.lhamacorp.lhamachat.domain.push.PushKeys;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.security.Signature;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WebPushSenderTest {

    @Test
    void createsKeysOnceAndSignsWithThem() throws Exception {
        MongoTemplate mongo = mock(MongoTemplate.class);
        when(mongo.insert(any(PushKeys.class))).thenAnswer(call -> call.getArgument(0));
        WebPushSender sender = new WebPushSender(new ObjectMapper(), mongo);

        String publicKey = sender.publicKey();
        String[] parts = sender.token(URI.create("https://web.push.apple.com/abc")).split("\\.");

        Signature signature = Signature.getInstance("SHA256withECDSAinP1363Format");
        signature.initVerify(WebPushCrypto.publicKey(Base64.getUrlDecoder().decode(publicKey)));
        signature.update((parts[0] + "." + parts[1]).getBytes());
        assertTrue(signature.verify(Base64.getUrlDecoder().decode(parts[2])));
        verify(mongo, times(1)).insert(any(PushKeys.class));
    }
}
