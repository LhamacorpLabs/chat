package com.lhamacorp.lhamachat.api.dto;

import java.util.List;

public record PagedMessageResponse(
    List<MessageResponse> messages,
    String nextCursor,
    String prevCursor,
    boolean hasMore
) {
}