package com.apinexus.server.auth;

import com.apinexus.server.audit.AuditService;
import com.apinexus.server.common.Failure;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.core.env.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class IdentityService implements ApplicationRunner {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final Accounts accounts;
    private final JdbcTemplate db;
    private final AuditService audit;
    private final BCryptPasswordEncoder bcrypt;
    private final JwtEncoder encoder;
    private final boolean local;
    private final String dummy;
    @Value("${app.admin-email}") private String adminEmail;
    @Value("${app.admin-password}") private String adminPassword;

    IdentityService(Accounts accounts, JdbcTemplate db, AuditService audit, BCryptPasswordEncoder bcrypt,
                    JwtEncoder encoder, Environment env) {
        this.accounts = accounts;
        this.db = db;
        this.audit = audit;
        this.bcrypt = bcrypt;
        this.encoder = encoder;
        this.local = env.acceptsProfiles(Profiles.of("dev", "test"));
        this.dummy = bcrypt.encode(random());
    }

    record Profile(UUID id, String email, String displayName, Account.Role role) {
        Profile(Account a) { this(a.id, a.email, a.displayName, a.role); }
    }
    record Tokens(UUID sessionId, String access, String refresh, long lifetime) {}

    private static String random() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    static String email(String raw) { return raw.strip().toLowerCase(Locale.ROOT); }

    private String encode(String password) {
        if (password.isBlank() || password.length() < 12 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new Failure(HttpStatus.BAD_REQUEST, "Password needs 12 characters and at most 72 UTF-8 bytes");
        }
        return bcrypt.encode(password);
    }

    @Override
    public void run(ApplicationArguments ignored) {
        if (adminEmail.isBlank() && adminPassword.isBlank()) return;
        if (!adminEmail.matches("[^@ ]+@[^@ ]+[.][^@ ]+") || adminEmail.length() > 254 || adminPassword.isBlank()) {
            throw new IllegalStateException("Invalid bootstrap configuration");
        }
        db.execute("lock table accounts in exclusive mode");
        if (accounts.count() > 0) return;
        Account a = new Account();
        a.email = email(adminEmail);
        a.displayName = "Super Admin";
        a.passwordHash = encode(adminPassword);
        a.role = Account.Role.SUPER_ADMIN;
        a.active = true;
        accounts.saveAndFlush(a);
        audit.record(null, a.id, "BOOTSTRAP");
    }

    void register(String raw, String name, String password) {
        if (!local) throw new Failure(HttpStatus.SERVICE_UNAVAILABLE, "Self-registration unavailable");
        Account a = new Account();
        a.email = email(raw);
        a.displayName = name.strip();
        a.passwordHash = encode(password);
        a.active = true;
        try {
            accounts.saveAndFlush(a);
        } catch (DataIntegrityViolationException ex) {
            throw new Failure(HttpStatus.CONFLICT, "Registration unavailable");
        }
        audit.record(null, a.id, "REGISTER");
    }

    private boolean matches(String raw, String encoded) {
        return raw.getBytes(StandardCharsets.UTF_8).length <= 72 && bcrypt.matches(raw, encoded);
    }

    Tokens login(String raw, String password) {
        Account a = accounts.findByEmail(email(raw)).orElse(null);
        if (!matches(password, a == null ? dummy : a.passwordHash) || a == null || !a.active) {
            audit.record(null, a == null ? null : a.id, "LOGIN_FAILED");
            return null;
        }
        UUID sid = UUID.randomUUID();
        Instant end = Instant.now().plus(Duration.ofDays(7));
        db.update("insert into login_sessions(id,account_id,expires_at) values (?,?,?)",
                sid, a.id, java.sql.Timestamp.from(end));
        audit.record(a.id, a.id, "LOGIN");
        return issue(a, sid, end);
    }

    private Tokens issue(Account a, UUID sid, Instant end) {
        String refresh = random();
        db.update("insert into refresh_tokens(token_hash,session_id) values (?,?)", hash(refresh), sid);
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(600);
        var claims = JwtClaimsSet.builder().issuer("api-nexus").subject(a.id.toString())
                .id(UUID.randomUUID().toString()).issuedAt(now).expiresAt(end.isBefore(expiry) ? end : expiry)
                .claim("sid", sid.toString()).claim("role", a.role.name()).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return new Tokens(sid, encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(),
                refresh, Duration.between(now, end).toSeconds());
    }

    record BrowserAccount(UUID sessionId, UUID id, String email, String displayName, String role) {}

    List<BrowserAccount> browserAccounts(Map<UUID,String> cookies) {
        List<BrowserAccount> result = new ArrayList<>();
        cookies.forEach((sid, token) -> result.addAll(db.query("""
                select s.id,a.id,a.email,a.display_name,a.role
                from login_sessions s join accounts a on a.id=s.account_id
                join refresh_tokens t on t.session_id=s.id
                where s.id=? and t.token_hash=? and t.consumed_at is null
                and s.revoked_at is null and s.expires_at>clock_timestamp() and a.active
                """, (r,i) -> new BrowserAccount(sid, r.getObject(2, UUID.class),
                    r.getString(3), r.getString(4), r.getString(5)), sid, hash(token))));
        return result;
    }

    void logoutBrowser(Map<UUID,String> cookies) {
        for (BrowserAccount account : browserAccounts(cookies)) {
            if (db.update("update login_sessions set revoked_at=now() where id=? and account_id=? and revoked_at is null",
                    account.sessionId(), account.id()) == 1)
                audit.record(account.id(), account.id(), "SESSION_REVOKED");
        }
    }

    // Return normally on replay so revocation commits before the controller returns 401.
    Tokens refresh(UUID selector, String token) {
        if (token == null || token.length() != 43) return null;
        String digest = hash(token);
        var owners = db.queryForList("""
                select s.account_id from refresh_tokens t join login_sessions s on s.id=t.session_id
                where t.token_hash=? and s.id=?
                """, UUID.class, digest, selector);
        if (owners.isEmpty()) return null;
        Account a = lock(owners.getFirst());
        var sessions = db.queryForList("""
                select s.id,s.expires_at,t.consumed_at from refresh_tokens t join login_sessions s on s.id=t.session_id
                where t.token_hash=? and s.revoked_at is null and s.expires_at>clock_timestamp()
                for update of s,t
                """, digest);
        if (!a.active || sessions.isEmpty()) return null;
        var row = sessions.getFirst();
        UUID sid = (UUID) row.get("id");
        if (row.get("consumed_at") != null) {
            revoke(a.id, sid);
            audit.record(a.id, a.id, "REFRESH_REPLAY");
            return null;
        }
        db.update("update refresh_tokens set consumed_at=now() where token_hash=?", digest);
        audit.record(a.id, a.id, "REFRESH");
        return issue(a, sid, ((java.sql.Timestamp) row.get("expires_at")).toInstant());
    }

    private Account lock(UUID id) {
        return accounts.findLockedById(id).orElseThrow(() -> new Failure(HttpStatus.NOT_FOUND, "Account unavailable"));
    }

    Profile profile(UUID id) { return new Profile(accounts.findById(id).orElseThrow()); }

    Profile rename(UUID id, String name) {
        Account a = lock(id);
        a.displayName = name.strip();
        audit.record(id, id, "PROFILE_CHANGED");
        return new Profile(a);
    }

    void password(UUID id, String current, String next) {
        Account a = lock(id);
        if (!matches(current, a.passwordHash)) throw Failure.unauthorized();
        a.passwordHash = encode(next);
        revokeAll(id);
        audit.record(id, id, "PASSWORD_CHANGED");
    }

    void active(UUID actor, UUID target, boolean active) {
        if (profile(actor).role() != Account.Role.SUPER_ADMIN) throw new Failure(HttpStatus.FORBIDDEN, "Admin required");
        Account a = lock(target);
        if (a.role == Account.Role.SUPER_ADMIN) throw new Failure(HttpStatus.FORBIDDEN, "Protected account");
        a.active = active;
        a.activationHash = null;
        a.activationUntil = null;
        if (!active) revokeAll(target);
        audit.record(actor, target, active ? "ADMIN_ACTIVATE" : "DEACTIVATE");
    }

    private void revokeAll(UUID id) {
        db.update("update login_sessions set revoked_at=now() where account_id=? and revoked_at is null", id);
    }

    void revoke(UUID owner, UUID sid) {
        int rows = db.update("""
                update login_sessions set revoked_at=now() where id=? and account_id=? and revoked_at is null
                """, sid, owner);
        if (rows == 0) throw new Failure(HttpStatus.NOT_FOUND, "Session unavailable");
        audit.record(owner, owner, "SESSION_REVOKED");
    }

    record Session(UUID id, Instant createdAt, Instant expiresAt) {}

    record Summary(UUID id, String email, String displayName, String role, boolean active) {}

    List<Summary> directory(UUID actor, int page, int size, String sort) {
        if (profile(actor).role() != Account.Role.SUPER_ADMIN) throw new Failure(HttpStatus.FORBIDDEN, "Admin required");
        String direction = AuditService.order(page, size, sort);
        return db.query("select id,email,display_name,role,active from accounts order by created_at"
                + direction + ",id limit ? offset ?", (row, index) -> new Summary(
                row.getObject("id", UUID.class), row.getString("email"), row.getString("display_name"),
                row.getString("role"), row.getBoolean("active")), size, page * size);
    }

    List<Session> sessions(UUID id, int page, int size, String sort) {
        String direction = AuditService.order(page, size, sort);
        return db.query("""
                select id,created_at,expires_at from login_sessions
                where account_id=? and revoked_at is null and expires_at>now() order by created_at
                """ + direction + ",id limit ? offset ?", (row, index) -> new Session(
                row.getObject("id", UUID.class), row.getTimestamp("created_at").toInstant(),
                row.getTimestamp("expires_at").toInstant()), id, size, page * size);
    }
}
