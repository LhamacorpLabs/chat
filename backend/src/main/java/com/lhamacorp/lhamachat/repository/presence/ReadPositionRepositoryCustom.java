package com.lhamacorp.lhamachat.repository.presence;

import java.time.Instant;

public interface ReadPositionRepositoryCustom {

    /** Moves the user's read position forward. An older position is ignored. */
    void advance(String chatId, String userId, Instant lastReadAt);
}
