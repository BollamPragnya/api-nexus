package com.apinexus.server.auth;

import com.apinexus.server.common.Failure;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
class LoginLimiter {
    private final Map<String,Integer> attempts = new HashMap<>();
    private long window;

    synchronized void check(String source) {
        long now = System.currentTimeMillis() / 60000;
        if (now != window) {
            attempts.clear();
            window = now;
        }
        if (attempts.size() >= 10000 || attempts.merge(source, 1, Integer::sum) > 10) {
            throw new Failure(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Try again next minute");
        }
    }
}
