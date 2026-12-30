package com.lhamacorp.lhamachat.api.message.dto;

import java.util.List;

/** With {@code tooMany} changes none are included: start again from the newest page. */
public record ChangesResponse(List<MessageResponse> messages, long version, boolean tooMany) {
}
