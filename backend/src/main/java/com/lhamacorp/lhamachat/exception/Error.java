package com.lhamacorp.lhamachat.exception;

import lombok.Data;

import java.time.Instant;

@Data
public class Error {

    private String message;
    private Instant date = Instant.now();

    public Error(String message) {
        this.message = message;
    }
}
