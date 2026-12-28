package com.lhamacorp.lhamachat.domain.presence;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** A window the user is using right now, refreshed by its heartbeats. */
@Document("activeDevices")
public record ActiveDevice(@Id String id, String userId, Instant activeAt) {

    public static String id(String userId, String deviceId) {
        return userId + ":" + deviceId;
    }
}
