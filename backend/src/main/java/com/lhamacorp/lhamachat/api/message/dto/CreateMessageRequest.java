package com.lhamacorp.lhamachat.api.message.dto;

/** {@code id} is a UUID made by the device, which sends the same one again when it retries. */
public record CreateMessageRequest(String id, String message) {
}
