package com.apinexus.server.execution;

import com.apinexus.server.security.outbound.Destination;
import com.github.tomakehurst.wiremock.WireMockServer;
import java.net.URI;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TransportBoundaryTest {
    @Test void blockedRequestNeverResolves() {
        Destination policy=mock(Destination.class);
        var response=new Transport(policy).send(new Transport.Input("POST","http://example.invalid",Map.of(),
                "text/plain","a".repeat(1048577),1000));
        assertEquals("INVALID",response.error());
        verifyNoInteractions(policy);
    }

    @Test void crossOriginRedirectNeverReceivesCredentials() throws Exception {
        WireMockServer server=new WireMockServer(options().bindAddress("127.0.0.1").dynamicPort());
        server.start();
        try {
            String base="http://127.0.0.1:"+server.port();
            server.stubFor(get("/first").willReturn(aResponse().withStatus(302)
                    .withHeader("Location","http://localhost:"+server.port()+"/second")));
            var env=new MockEnvironment();
            env.setActiveProfiles("test");
            var policy=spy(new Destination("",base,env));
            var client=new Transport(policy);
            var result=client.send(new Transport.Input("GET",base+"/first",Map.of("Authorization","Bearer synthetic"),
                    "text/plain","",5000));
            assertEquals("BLOCKED",result.error());
            verify(policy).resolve(URI.create(base+"/first"));
            server.verify(1,getRequestedFor(urlEqualTo("/first")));
            server.verify(0,getRequestedFor(urlEqualTo("/second")));
        } finally { server.stop(); }
    }
}
