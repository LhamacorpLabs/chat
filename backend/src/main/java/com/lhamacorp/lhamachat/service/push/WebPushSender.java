package com.lhamacorp.lhamachat.service.push;

import com.lhamacorp.lhamachat.domain.push.PushSubscription;
import com.lhamacorp.lhamachat.domain.push.PushKeys;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;

@Component
public class WebPushSender {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final String TTL_SECONDS = "86400";

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private static final String SUBJECT = "https://chat.lhamacorp.com";
    private static final String KEYS_ID = "vapid";

    private final ObjectMapper objectMapper;
    private final MongoTemplate mongo;
    private PushKeys keys;

    public WebPushSender(ObjectMapper objectMapper, MongoTemplate mongo) {
        this.objectMapper = objectMapper;
        this.mongo = mongo;
    }

    public synchronized String publicKey() {
        return keys().publicKey();
    }

    private synchronized PushKeys keys() {
        if (keys == null) {
            keys = mongo.findById(KEYS_ID, PushKeys.class);
        }
        if (keys == null) {
            try {
                keys = mongo.insert(newKeys());
            } catch (DuplicateKeyException e) {
                keys = mongo.findById(KEYS_ID, PushKeys.class);
            }
        }
        return keys;
    }

    private static PushKeys newKeys() {
        try {
            KeyPair pair = WebPushCrypto.generate();
            return new PushKeys(KEYS_ID,
                    encode(WebPushCrypto.encode((ECPublicKey) pair.getPublic())),
                    encode(pair.getPrivate().getEncoded()));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public int send(PushSubscription subscription, byte[] payload)
            throws IOException, InterruptedException, GeneralSecurityException {
        Base64.Decoder decoder = Base64.getUrlDecoder();
        byte[] body = WebPushCrypto.encrypt(payload,
                decoder.decode(subscription.p256dh()), decoder.decode(subscription.auth()));

        URI endpoint = URI.create(subscription.endpoint());
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(TIMEOUT)
                .header("Authorization", "vapid t=" + token(endpoint) + ", k=" + publicKey())
                .header("Content-Encoding", "aes128gcm")
                .header("Content-Type", "application/octet-stream")
                .header("TTL", TTL_SECONDS)
                .header("Urgency", "high")
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    String token(URI endpoint) throws GeneralSecurityException {
        String header = encode(objectMapper.writeValueAsBytes(Map.of("typ", "JWT", "alg", "ES256")));
        String claims = encode(objectMapper.writeValueAsBytes(Map.of(
                "aud", endpoint.getScheme() + "://" + endpoint.getAuthority(),
                "exp", System.currentTimeMillis() / 1000 + Duration.ofHours(12).toSeconds(),
                "sub", SUBJECT)));

        Signature signature = Signature.getInstance("SHA256withECDSAinP1363Format");
        signature.initSign(WebPushCrypto.privateKey(Base64.getUrlDecoder().decode(keys().privateKey())));
        signature.update((header + "." + claims).getBytes(UTF_8));
        return header + "." + claims + "." + encode(signature.sign());
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
