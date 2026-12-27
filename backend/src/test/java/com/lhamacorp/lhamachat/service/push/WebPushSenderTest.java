package com.lhamacorp.lhamachat.service.push;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.security.Signature;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class WebPushSenderTest {

    private static final String PUBLIC_KEY = "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8";
    private static final String PRIVATE_KEY = "yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw";

    @Test
    void signsAVapidTokenForThePushServiceOrigin() throws Exception {
        WebPushSender sender = new WebPushSender(new ObjectMapper(), PUBLIC_KEY, PRIVATE_KEY, "https://chat.example.com");

        String[] parts = sender.token(URI.create("https://web.push.apple.com/abc/def")).split("\\.");

        String claims = new String(Base64.getUrlDecoder().decode(parts[1]));
        assertTrue(claims.contains("\"aud\":\"https://web.push.apple.com\""), claims);
        assertTrue(claims.contains("\"sub\":\"https://chat.example.com\""), claims);

        Signature signature = Signature.getInstance("SHA256withECDSAinP1363Format");
        signature.initVerify(WebPushCrypto.publicKey(Base64.getUrlDecoder().decode(PUBLIC_KEY)));
        signature.update((parts[0] + "." + parts[1]).getBytes());
        assertTrue(signature.verify(Base64.getUrlDecoder().decode(parts[2])));
    }

    @Test
    void isOffWithoutKeys() throws Exception {
        assertNull(new WebPushSender(new ObjectMapper(), "", "", "https://chat.example.com").publicKey());
    }
}
