package com.apinexus.server.execution;

import com.apinexus.server.security.outbound.Destination;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class TransportTest {
    @Test void trustedLocalOriginUsesRealLoopbackAndKeepsRedirectBoundaries() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        int port=server.getAddress().getPort();
        var env=new MockEnvironment();
        env.setActiveProfiles("test");
        var transport=new Transport(new Destination("", "http://127.0.0.1:8081",
                "http://localhost:"+port, env));
        server.createContext("/", e->{
            try(e) {
                if(e.getRequestURI().getPath().equals("/redirect")) {
                    e.getResponseHeaders().add("Location","http://127.0.0.1:"+port+"/");
                    e.sendResponseHeaders(302,-1);
                } else {
                    byte[] body="{\"status\":\"ok\"}".getBytes();
                    e.sendResponseHeaders(200,body.length);
                    e.getResponseBody().write(body);
                }
            }
        });
        server.start();
        try {
            var input=new Transport.Input("GET","http://localhost:"+port+"/",Map.of(),"text/plain","",5000);
            assertEquals("{\"status\":\"ok\"}",transport.send(input).body());
            assertEquals("BLOCKED",transport.send(new Transport.Input("GET",
                    "http://127.0.0.1:"+port+"/",Map.of(),"text/plain","",5000)).error());
            assertEquals("BLOCKED",transport.send(new Transport.Input("GET",
                    "http://localhost:"+port+"/redirect",Map.of(),"text/plain","",5000)).error());
        } finally {server.stop(0);}
    }
    @Test void realHttpLimitsAndRedirects() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        String origin="http://127.0.0.1:"+server.getAddress().getPort();
        var env=new MockEnvironment();
        env.setActiveProfiles("test");
        var transport=new Transport(new Destination("",origin,env));
        server.createContext("/", e->{
            try(e) {
                var path=e.getRequestURI().getPath();
                if(path.startsWith("/redirect")){
                    e.getResponseHeaders().add("Location",path.endsWith("safe")?"/":"http://localhost:80/");
                    e.sendResponseHeaders(302,-1);
                    return;
                }
                if(path.equals("/slow")) try {Thread.sleep(500);}catch(InterruptedException ignored){}
                var data=path.equals("/big")?new byte[2097153]:"ok".getBytes();
                e.sendResponseHeaders(200,data.length);
                e.getResponseBody().write(data);
            }
        });
        server.start();
        try {
            java.util.function.Function<String,Transport.Result> send=p->transport.send(new Transport.Input(
                    "GET",origin+p,Map.of(),"text/plain","",p.equals("/slow")?100:5000));
            assertEquals("ok",send.apply("/redirect-safe").body());
            assertEquals("BLOCKED",send.apply("/redirect").error());
            assertEquals("TOO_LARGE",send.apply("/big").error());
            assertEquals("TIMEOUT",send.apply("/slow").error());
        } finally {server.stop(0);}
    }
}
