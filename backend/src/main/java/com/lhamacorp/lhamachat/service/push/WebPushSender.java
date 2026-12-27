package com.lhamacorp.lhamachat.service.push;

import com.lhamacorp.lhamachat.domain.push.PushSubscription;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.Signature;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;

/** Delivers one notification to the push service of the subscriber's browser. */
@Component
public class WebPushSender {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    // How long a push service keeps a message for a device that is offline.
    private static final String TTL_SECONDS = "86400";

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final ObjectMapper objectMapper;
    private final String publicKey;
    private final PrivateKey privateKey;
    private final String subject;

    public WebPushSender(ObjectMapper objectMapper,
                         @Value("${chat.push.public-key:}") String publicKey,
                         @Value("${chat.push.private-key:}") String privateKey,
                         @Value("${chat.push.subject}") String subject) throws GeneralSecurityException {
        boolean configured = !publicKey.isBlank() && !privateKey.isBlank();
        this.objectMapper = objectMapper;
        this.publicKey = configured ? publicKey.trim() : null;
        this.privateKey = configured ? WebPushCrypto.privateKey(Base64.getUrlDecoder().decode(privateKey.trim())) : null;
        this.subject = subject;
    }

    /** The VAPID public key browsers subscribe with, or null when push isn't configured. */
    public String publicKey() {
        return publicKey;
    }

    /** Returns the push service's HTTP status. */
    public int send(PushSubscription subscription, byte[] payload)
            throws IOException, InterruptedException, GeneralSecurityException {
        Base64.Decoder decoder = Base64.getUrlDecoder();
        byte[] body = WebPushCrypto.encrypt(payload,
                decoder.decode(subscription.p256dh()), decoder.decode(subscription.auth()));

        URI endpoint = URI.create(subscription.endpoint());
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(TIMEOUT)
                .header("Authorization", "vapid t=" + token(endpoint) + ", k=" + publicKey)
                .header("Content-Encoding", "aes128gcm")
                .header("Content-Type", "application/octet-stream")
                .header("TTL", TTL_SECONDS)
                .header("Urgency", "high")
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    // Proves to the push service that the sender holds the key the browser subscribed with.
    String token(URI endpoint) throws GeneralSecurityException {
        String header = encode(objectMapper.writeValueAsBytes(Map.of("typ", "JWT", "alg", "ES256")));
        String claims = encode(objectMapper.writeValueAsBytes(Map.of(
                "aud", endpoint.getScheme() + "://" + endpoint.getAuthority(),
                "exp", System.currentTimeMillis() / 1000 + Duration.ofHours(12).toSeconds(),
                "sub", subject)));

        Signature signature = Signature.getInstance("SHA256withECDSAinP1363Format");
        signature.initSign(privateKey);
        signature.update((header + "." + claims).getBytes(UTF_8));
        return header + "." + claims + "." + encode(signature.sign());
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
