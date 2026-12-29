package com.apinexus.server.security.outbound;

import java.net.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class DestinationTest {
    @Test void explicitLocalOriginsAreScopedAndPinned() throws Exception {
        var env = new MockEnvironment().withProperty("unused", "value");
        env.setActiveProfiles("dev");
        var destination = new Destination("", "http://127.0.0.1:8081", "http://localhost:5000", env);
        assertEquals("127.0.0.1", destination.resolve(URI.create("http://localhost:5000/api/v1/health"))[0].getHostAddress());
        assertTrue(destination.resolve(URI.create("http://127.0.0.1:8081/api/v1/products"))[0].isLoopbackAddress());
        for (String blocked : new String[]{"http://localhost:5001", "http://127.0.0.1:5000",
                "http://localhost:8081", "http://10.0.0.1:5000", "http://localhost:5000.evil.invalid",
                "http://user@localhost:5000", "http://[::1]:5000", "http://localhost:5000/#fragment"}) {
            assertThrows(IllegalArgumentException.class, () -> destination.resolve(URI.create(blocked)), blocked);
        }
        assertThrows(IllegalArgumentException.class, () -> destination.redirect(
                URI.create("http://localhost:5000/a"), "http://127.0.0.1:8081/b"));
        env.setActiveProfiles("prod");
        var production = new Destination("", "http://127.0.0.1:8081", "http://localhost:5000", env);
        assertThrows(IllegalArgumentException.class, () -> production.resolve(URI.create("http://localhost:5000")));
        env.setActiveProfiles("test");
        assertTrue(new Destination("", "", "http://localhost:5000", env)
                .resolve(URI.create("http://localhost:5000"))[0].isLoopbackAddress());
        for (String invalid : new String[]{"http://10.0.0.1:5000", "http://localhost:5000/path",
                "http://localhost:5000/", "https://localhost:5000", "http://localhost", "http://user@localhost:5000"}) {
            assertThrows(IllegalArgumentException.class, () -> new Destination("", "", invalid, env), invalid);
        }
    }
    @ParameterizedTest
    @ValueSource(strings={"0.0.0.0","127.0.0.1","10.1.2.3","172.31.1.2","192.168.0.1","100.100.100.200",
            "169.254.169.254","168.63.129.16","224.0.0.1","::1","::","::ffff:127.0.0.1","fe80::1","fd00::1",
            "64:ff9b::a00:1","2002:7f00:1::1","2001:db8::1","ff02::1"})
    void mixedAnswersRejected(String ip) throws Exception {
        var answers = new InetAddress[]{InetAddress.getByName("8.8.8.8"), InetAddress.getByName(ip)};
        assertThrows(IllegalArgumentException.class, () -> Destination.validate(answers));
    }

    @Test void localExceptionAndRedirects() throws Exception {
        var env = new MockEnvironment();
        String base = "http://127.0.0.1:8081";
        var uri = URI.create(base + "/a");
        var prod = new Destination("",base,env);
        assertThrows(IllegalArgumentException.class, () -> prod.resolve(uri));
        env.setActiveProfiles("test");
        var local = new Destination("",base,env);
        assertTrue(local.resolve(uri)[0].isLoopbackAddress());
        assertEquals(URI.create(base+"/b"), local.redirect(uri,"/b"));
        for (var other : new String[]{"http://127.0.0.1:8080","https://example.invalid","file:///tmp",
                "http://user@127.0.0.1:8081","http://169.254.169.254"}) {
            assertThrows(IllegalArgumentException.class, () -> local.resolve(URI.create(other)));
            assertThrows(IllegalArgumentException.class, () -> local.redirect(uri,other));
        }
    }
}
