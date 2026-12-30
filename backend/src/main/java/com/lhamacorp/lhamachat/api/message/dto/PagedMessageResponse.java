package com.lhamacorp.lhamachat.api.message.dto;

import java.util.List;

/** {@code version} is the number of the chat's last entry when this was read. */
public record PagedMessageResponse(List<MessageResponse> messages, long version, boolean hasMore) {
}
