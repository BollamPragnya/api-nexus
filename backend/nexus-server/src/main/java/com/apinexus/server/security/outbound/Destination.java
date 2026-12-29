package com.apinexus.server.security.outbound;

import java.net.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class Destination {
    private org.springframework.jdbc.core.simple.JdbcClient database;
    private final boolean development;

    @Autowired
    void database(org.springframework.jdbc.core.simple.JdbcClient client) { database = client; }

    boolean development() { return development; }

    Set<String> configured() {
        var origins = new TreeSet<>(localOrigins);
        if (!sandbox.isBlank()) origins.add(sandbox);
        return origins;
    }

    static boolean local(String origin) {
        return origin != null && origin.matches("http://(localhost|127[.]0[.]0[.]1):[1-9][0-9]{0,4}")
                && URI.create(origin).getPort() <= 65535;
    }

    private boolean approved(String origin) {
        return development && database != null && local(origin)
                && database.sql("select exists(select 1 from trusted_local_apis where origin=?)")
                    .param(origin).query(Boolean.class).single();
    }

    private final Set<String> allowed;
    private final String sandbox;
    private final Set<String> localOrigins;

    @Autowired
    public Destination(@Value("${nexus.allowed-origins:}") String origins,
                       @Value("${nexus.sandbox-origin:}") String sandbox,
                       @Value("${nexus.trusted-local-origins:}") String local, Environment env) {
        development = env.matchesProfiles("dev", "test") && !env.matchesProfiles("prod");
        this.allowed = new HashSet<>(Arrays.asList(origins.split(",")));
        this.sandbox = development ? sandbox : "";
        this.localOrigins = new HashSet<>();
        if (development && !local.isBlank()) {
            for (String item : local.split(",", -1)) {
                URI uri = URI.create(item);
                if (!item.equals(origin(uri)) || !"http".equals(uri.getScheme())
                        || !("localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost()))
                        || uri.getPort() < 1) throw new IllegalArgumentException("Invalid trusted local origin");
                localOrigins.add(item);
            }
        }
    }

    public Destination(String origins, String sandbox, Environment env) {
        this(origins, sandbox, "", env);
    }
    public static String origin(URI uri) {
        if (uri.getHost() == null || uri.getRawUserInfo() != null || uri.getRawFragment() != null
                || uri.getRawAuthority().contains("%") || uri.getPort() > 65535 || uri.getPort() == 0
                || uri.toASCIIString().length() > 8192) throw new IllegalArgumentException();
        return uri.getScheme() + "://" + uri.getRawAuthority();
    }

    public URI redirect(URI from, String location) {
        URI next = from.resolve(location);
        if (!origin(from).equals(origin(next))) throw new IllegalArgumentException();
        return next;
    }

    public InetAddress[] resolve(URI uri) throws UnknownHostException {
        String target = origin(uri);
        if (localOrigins.contains(target) || approved(target)) return new InetAddress[]{InetAddress.getByName("127.0.0.1")};
        if (target.equals(sandbox) && "http".equals(uri.getScheme()) && uri.getPort() > 0
                && "127.0.0.1".equals(uri.getHost())) return new InetAddress[]{InetAddress.getByName("127.0.0.1")};
        if (!"https".equals(uri.getScheme()) || !allowed.contains(target)) throw new IllegalArgumentException();
        return validate(InetAddress.getAllByName(uri.getHost()));
    }

    static InetAddress[] validate(InetAddress[] answers) {
        if (answers.length == 0) throw new IllegalArgumentException();
        for (var address : answers) {
            byte[] bytes = address.getAddress();
            int a = bytes[0] & 255, b = bytes[1] & 255, c = bytes[2] & 255;
            boolean forbidden = bytes.length == 4
                ? a == 0 || a == 10 || a == 127 || a >= 224 || a == 100 && b >= 64 && b <= 127
                  || a == 169 && b == 254 || a == 172 && b >= 16 && b <= 31
                  || a == 192 && (b == 168 || b == 0 || b == 88 && c == 99)
                  || a == 198 && (b == 18 || b == 19 || b == 51 && c == 100)
                  || a == 203 && b == 0 && c == 113 || address.getHostAddress().equals("168.63.129.16")
                : (a & 224) != 32 || a == 32 && (b == 2 || b == 1 && (c < 2 || c == 13 && bytes[3] == (byte)184))
                  || a == 63 && (b & 240) == 240;
            if (forbidden) throw new IllegalArgumentException();
        }
        return answers;
    }
}
