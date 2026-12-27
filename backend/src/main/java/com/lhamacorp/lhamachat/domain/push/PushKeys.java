package com.lhamacorp.lhamachat.domain.push;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("pushKeys")
public record PushKeys(@Id String id, String publicKey, String privateKey) {
}
