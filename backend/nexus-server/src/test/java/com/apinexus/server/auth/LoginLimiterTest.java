package com.apinexus.server.auth;

import com.apinexus.server.common.Failure;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LoginLimiterTest {
    @Test void limitsArePerSource() {
        var limiter = new LoginLimiter();
        for (int i = 0; i < 10; i++) limiter.check("a");
        assertEquals(429, assertThrows(Failure.class, () -> limiter.check("a")).status.value());
        assertDoesNotThrow(() -> limiter.check("b"));
    }
}
