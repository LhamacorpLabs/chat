package com.lhamacorp.lhamachat.api.message.dto;

import java.util.List;

public record PagedMessageResponse(
    List<MessageResponse> messages,
    String nextCursor,
    String prevCursor,
    boolean hasMore
) {
}