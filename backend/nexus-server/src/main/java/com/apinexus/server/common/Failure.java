package com.apinexus.server.common;

import org.springframework.http.HttpStatus;

public class Failure extends RuntimeException {
    public final HttpStatus status;

    public Failure(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public static Failure unauthorized() {
        return new Failure(HttpStatus.UNAUTHORIZED, "Invalid or expired credentials");
    }
}
