package com.apinexus.server;

import com.apinexus.engine.*;
import com.fasterxml.jackson.databind.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import org.springframework.boot.test.web.server.LocalServerPort;
import jakarta.servlet.http.Cookie;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc(printOnlyOnFailure = false, print = org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint.NONE)
@ActiveProfiles("test")
class IdentityIT {
    static final String ADMIN = "admin@example.invalid";
    static final String PASS = UUID.randomUUID().toString();
    static final String API = "/api/v1";
    static final String AUTH = API + "/auth";
    static PostgreSQLContainer<?> container;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;
    @LocalServerPort int port;
    Cookie csrf;
    String token;
    private static final java.util.concurrent.atomic.AtomicInteger CLIENTS = new java.util.concurrent.atomic.AtomicInteger();
    private final String client = "192.0.2." + CLIENTS.incrementAndGet();

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry props) {
        if (System.getenv("NEXUS_TEST_URL") == null) {
            container = new PostgreSQLContainer<>("postgres:18");
            container.start();
            props.add("spring.datasource.url", container::getJdbcUrl);
            props.add("spring.datasource.username", container::getUsername);
            props.add("spring.datasource.password", container::getPassword);
        } else {
            props.add("spring.datasource.url", () -> System.getenv("NEXUS_TEST_URL"));
            props.add("spring.datasource.username", () -> "nexus_test");
            props.add("spring.datasource.password", () -> System.getenv("NEXUS_TEST_PASSWORD"));
        }
        props.add("app.admin-email", () -> ADMIN);
        props.add("app.admin-password", () -> PASS);
        byte[] key = new byte[32];
        new java.security.SecureRandom().nextBytes(key);
        props.add("app.signing-key", () -> Base64.getEncoder().encodeToString(key));
        byte[] vaultKey = new byte[32];
        new java.security.SecureRandom().nextBytes(vaultKey);
        props.add("NEXUS_VAULT_KEY", () -> Base64.getEncoder().encodeToString(vaultKey));
    }

    @AfterAll static void release() {
        if (container != null) container.stop();
    }

    @BeforeEach void csrf() throws Exception {
        var response = call(get(AUTH + "/csrf"), 200);
        csrf = response.getCookie("XSRF-TOKEN");
        token = read(response).get("token").asText();
    }

    JsonNode read(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsByteArray());
    }

    MockHttpServletResponse call(MockHttpServletRequestBuilder request, int expected) throws Exception {
        return mvc.perform(request).andExpect(status().is(expected))
                .andExpect(header().exists("X-Correlation-ID")).andReturn().getResponse();
    }

    MockHttpServletRequestBuilder write(MockHttpServletRequestBuilder request, Object data) throws Exception {
        return request.cookie(csrf).header("X-XSRF-TOKEN", token).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(data));
    }

    MockHttpServletResponse login(String email, String password, int status) throws Exception {
        return call(write(post(AUTH + "/login").with(request -> {
            request.setRemoteAddr(client);
            return request;
        }), Map.of("email", email, "password", password)), status);
    }

    String bearer(MockHttpServletResponse response) throws Exception {
        return "Bearer " + read(response).get("accessToken").asText();
    }

    String viewer() throws Exception {
        String email = UUID.randomUUID() + "@example.invalid";
        var input = Map.of("email", email, "displayName", "Demo", "password", PASS);
        var registration = call(write(post(AUTH + "/register"), input), 201);
        assertTrue(read(registration).get("active").asBoolean());
        return email;
    }

    @Autowired org.springframework.security.oauth2.jwt.JwtEncoder testEncoder;
    @Autowired org.springframework.security.oauth2.jwt.JwtDecoder testDecoder;

    @Test void expiredAccessWithOtherwiseLiveSession() throws Exception {
        String current = bearer(login(viewer(), PASS, 200));
        call(get(API + "/me"), 200, current);
        var jwt = testDecoder.decode(current.substring(7));
        var now = java.time.Instant.now();
        var claims = org.springframework.security.oauth2.jwt.JwtClaimsSet.builder()
                .claims(values -> values.putAll(jwt.getClaims()))
                .issuedAt(now.minusSeconds(601)).expiresAt(now.minusSeconds(1)).build();
        var header = org.springframework.security.oauth2.jwt.JwsHeader.with(
                org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build();
        var expired = testEncoder.encode(org.springframework.security.oauth2.jwt.JwtEncoderParameters.from(header, claims));
        call(get(API + "/me"), 401, "Bearer " + expired.getTokenValue());
        call(get(API + "/me"), 200, current);
    }

    @Test void browserSessionsRequireMatchingLiveCredentials() throws Exception {
        var a = login(viewer(), PASS, 200);
        var b = login(viewer(), PASS, 200);
        String first = read(a).get("sessionId").asText();
        String second = read(b).get("sessionId").asText();
        var ca = a.getCookie("nexus_refresh_" + first);
        var cb = b.getCookie("nexus_refresh_" + second);
        var profile = call(get(API + "/me").cookie(csrf), 200, bearer(a));
        assertNull(profile.getCookie("XSRF-TOKEN"), "Bearer reads must not clear another tab's CSRF cookie");
        var swapped = new jakarta.servlet.http.Cookie(ca.getName(), cb.getValue());
        var endpoint = AUTH + "/refresh?sessionId=" + first;
        call(write(post(endpoint).cookie(swapped), Map.of()), 401);
        assertTrue(read(call(get(AUTH + "/accounts").cookie(swapped), 200)).isEmpty());
        assertEquals(2, read(call(get(AUTH + "/accounts").cookie(ca, cb), 200)).size());
        db.update("update login_sessions set expires_at=now()-interval '1 second' where id=?", UUID.fromString(first));
        call(write(post(endpoint).cookie(ca, cb), Map.of()), 401);
        call(get(API + "/me"), 401, bearer(a));
        var remaining = read(call(get(AUTH + "/accounts").cookie(ca, cb), 200));
        assertEquals(1, remaining.size());
        assertEquals(second, remaining.get(0).get("sessionId").asText());
        call(write(post(AUTH + "/logout-all").cookie(ca), Map.of()), 204);
        call(get(API + "/me"), 200, bearer(b));
    }

    @Test void rotateAndDetectReplay() throws Exception {
        var login = login(viewer(), PASS, 200);
        String sid = read(login).get("sessionId").asText();
        String refresh = AUTH + "/refresh?sessionId=" + sid;
        var cookie = login.getCookie("nexus_refresh_" + sid);
        call(write(post(refresh), Map.of()), 401);
        call(write(post(AUTH + "/refresh?sessionId=" + UUID.randomUUID()).cookie(cookie), Map.of()), 401);
        call(post(AUTH + "/logout-all").cookie(cookie), 403);
        assertTrue(cookie.isHttpOnly());
        assertTrue(login.getHeader("Set-Cookie").contains("SameSite=Strict"));
        assertFalse(read(login).has("refreshToken"));
        call(post(refresh).cookie(cookie), 403);
        var rotated = call(write(post(refresh).cookie(cookie), Map.of()), 200);
        assertNotEquals(cookie.getValue(), rotated.getCookie(cookie.getName()).getValue());
        call(get(API + "/me").header("Authorization", bearer(rotated)), 200);
        call(write(post(refresh).cookie(cookie), Map.of()), 401);
        call(get(API + "/me").header("Authorization", bearer(rotated)), 401);
        call(write(post(refresh).cookie(rotated.getCookie(cookie.getName())), Map.of()), 401);
    }

    @Test void permissionsAndDeactivation() throws Exception {
        String viewer = bearer(login(viewer(), PASS, 200));
        String admin = bearer(login(ADMIN, PASS, 200));
        JsonNode profile = read(call(get(API + "/me").header("Authorization", viewer), 200));
        assertEquals("VIEWER", profile.get("role").asText());
        assertFalse(profile.has("passwordHash"));
        String path = API + "/admin/accounts/" + profile.get("id").asText();
        var state = Map.of("active", false);
        call(write(patch(path), state).header("Authorization", viewer), 403);
        call(get(API + "/admin/audit").header("Authorization", viewer), 403);
        call(get(API + "/admin/accounts").header("Authorization", viewer), 403);
        assertFalse(read(call(get(API + "/admin/accounts").header("Authorization", admin), 200))
                .get(0).has("passwordHash"));
        var sessions = read(call(get(API + "/me/sessions").header("Authorization", viewer), 200));
        String session = API + "/me/sessions/" + sessions.get(0).get("id").asText();
        call(write(delete(session), Map.of()).header("Authorization", admin), 404);
        call(write(patch(path), state).header("Authorization", admin), 204);
        call(get(API + "/me").header("Authorization", viewer), 401);
        var events = read(call(get(API + "/admin/audit?action=DEACTIVATE&size=1&sort=asc")
                .header("Authorization", admin), 200));
        assertEquals("DEACTIVATE", events.get(0).get("action").asText());
        call(write(patch(path), Map.of("active", true)).header("Authorization", admin), 204);
        call(get(API + "/me").header("Authorization", viewer), 401);
    }

    @Test void profilePasswordAndLogout() throws Exception {
        String email = viewer();
        String access = bearer(login(email, PASS, 200));
        String updated = UUID.randomUUID().toString();
        var profile = read(call(write(patch(API + "/me"), Map.of("displayName", "Renamed"))
                .header("Authorization", access), 200));
        assertEquals("Renamed", profile.get("displayName").asText());
        call(write(post(API + "/me/password"), Map.of("currentPassword", PASS, "newPassword", updated))
                .header("Authorization", access), 204);
        call(get(API + "/me").header("Authorization", access), 401);
        login(email, PASS, 401);
        var current = login(email, updated, 200);
        call(write(post(AUTH + "/logout"), Map.of()).header("Authorization", bearer(current)), 204);
        call(get(API + "/me").header("Authorization", bearer(current)), 401);
        String sid = read(current).get("sessionId").asText();
        call(write(post(AUTH + "/refresh?sessionId=" + sid).cookie(current.getCookie("nexus_refresh_" + sid)), Map.of()), 401);
    }

    record Lab(String owner, String developer, String root, String registry, String api, String id) {}

    Lab lab() throws Exception {
        String email=viewer();
        String owner=bearer(login(ADMIN,PASS,200)), dev=bearer(login(email,PASS,200));
        String org=API+"/organizations/"+read(call(write(post(API+"/organizations"),Map.of("name","Lab")),201,owner)).get("id").asText();
        String spaces=org+"/workspaces";
        String root=spaces+"/"+read(call(write(post(spaces),Map.of("name","Contracts")),201,owner)).get("id").asText();
        String invitationId=read(call(write(post(root+"/invitations"),Map.of("email",email,"role","DEVELOPER")),200,owner))
                .get("id").asText();
        call(write(post(API+"/invitations/accept"),Map.of("id",invitationId)),200,dev);
        String registry=root+"/apis";
        var input=Map.of("name","Users","owner","Team","description","Synthetic","baseUrl","https://example.invalid","status","DRAFT");
        String id=read(call(write(post(registry),input),201,dev)).get("id").asText();
        call(write(post(registry),input),409,dev);
        return new Lab(owner,dev,root,registry,registry+"/"+id,id);
    }

    Map<String,String> fixture(String name) throws Exception {
        return Map.of("format","YAML","source",Files.readString(Path.of("../../mock-specifications/users/"+name+".yaml")));
    }

    @Test void executionHistoryExcludesCredentials() throws Exception {
        Lab lab=lab();
        var path=lab.root+"/executions";
        var input=Map.of("method","GET","url","http://localhost:80/?secret=never-store",
                "headers",Map.of("Authorization","never-store"),"media","text/plain","body","","timeout",5000);
        assertEquals("BLOCKED",read(call(write(post(path),input),200,lab.developer)).get("error").asText());
        var rows=read(call(get(path),200,lab.owner));
        assertEquals(1,rows.size());
        assertFalse(rows.toString().contains("never-store"));
    }

    @Test void collectionVaultAndHistory() throws Exception {
        var lab=lab();
        String path=lab.root+"/library";
        String secret=UUID.randomUUID().toString();
        var credential=Map.of("name","fixture","value",secret);
        call(write(put(path+"/secrets"),credential),403,lab.developer);
        call(write(put(path+"/secrets"),credential),200,lab.owner);
        var bytes=db.queryForObject("select sealed from workspace_secrets where name='fixture'",byte[].class);
        assertFalse(new String(bytes).contains(secret));
        var request=Map.of("method","GET","url","http://localhost/blocked","headers",Map.of("Authorization","Bearer @secret:fixture"),
                "body","","media","application/json","timeout",3000);
        var item=Map.of("name","Probe","folder","Demo/Local","request",request,"variables",Map.of());
        var doc=Map.of("kind","collection","name","Sample","version",1,"items",List.of(item,item),"variables",Map.of());
        var single = new HashMap<String,Object>(doc);
        single.put("items",List.of(item));
        var preview = Map.of("document",single,"environment","");
        call(write(post(path+"/send"),Map.of("document",doc,"environment","")),400,lab.owner);
        call(write(post(path+"/send"),preview),403,lab.developer);
        var result = read(call(write(post(path+"/send"),preview),200,lab.owner));
        assertEquals("BLOCKED",result.get("error").asText());
        assertEquals("",result.get("body").asText());
        assertTrue(result.get("headers").isEmpty());
        assertTrue(read(call(get(path),200,lab.owner)).isEmpty());
        call(write(put(path),doc),403,lab.developer);
        call(write(put(path),doc),200,lab.owner);
        assertFalse(read(call(get(path),200,lab.owner)).toString().contains(secret));
        var run=Map.of("collection","Sample","environment","");
        call(write(post(path+"/run"),run),403,lab.developer);
        assertEquals(2,read(call(write(post(path+"/run"),run),200,lab.owner)).size());
        assertFalse(read(call(get(path+"/history"),200,lab.owner)).toString().contains(secret));
    }

    @Test void suiteDataAndHistory() throws Exception {
        var lab=lab();
        var path=lab.root+"/suites";
        var request=Map.of("method","GET","url","http://localhost/{{id}}","headers",Map.of(),
                "body","","media","application/json","timeout",3000);
        var item=Map.of("name","Probe","folder","Demo","request",request,"variables",Map.of());
        call(write(put(lab.root+"/library"),Map.of("kind","collection","name","Samples","version",1,
                "items",List.of(item),"variables",Map.of())),200,lab.owner);
        for(String format:List.of("CSV","JSON")) {
            var suite=new HashMap<String,Object>(Map.of("name","Demo","kind","negative","tags",List.of("local"),
                    "target",Map.of("collection","Samples","environment",""),"retries",1,"format",format,
                    "assertions",List.of(Map.of("type","STATUS","path","","expected","200"))));
            suite.put("dataset",format.equals("CSV")?"id\n1\n2":"[{\"id\":\"1\"},{\"id\":\"2\"}]");
            call(write(put(path),suite),200,lab.developer);
            var result=read(call(write(post(path+"/run").param("name","Demo"),Map.of()),200,lab.developer));
            assertEquals(2,result.get("failed").asInt());
            assertEquals(2,result.at("/entries/0/attempts").asInt());
            assertEquals(2,read(call(get(path+"/history/"+result.get("id").asText()),200,lab.owner)).size());
        }
        assertEquals(2,read(call(get(path+"/history"),200,lab.owner)).size());
    }

    @Autowired com.apinexus.server.monitor.Jobs jobs;

    @Test void persistentClaimAndAlert() throws Exception {
        var lab=lab();
        String path=lab.root+"/jobs";
        var plan=Map.of("name","Health","kind","HEALTH","target","http://localhost/private",
                "environment","","intervalSeconds",600,"expectedStatus",200,"timeout",2000,"latency",1500,
                "threshold",3,"retries",0);
        call(write(post(path),plan),403,lab.developer);
        var id=UUID.fromString(read(call(write(post(path),plan),200,lab.owner)).asText());
        // The scheduler or one of the two competitors may claim the first slot.
        try(var pool=java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            pool.submit(()->jobs.run(id,false));
            pool.submit(()->jobs.run(id,false));
        }
        for(int i=0;i<50 && db.queryForObject("select count(*) from job_runs where job_id=?",Integer.class,id)==0;i++)
            Thread.sleep(100);
        assertEquals(1,read(call(get(path+"/"+id),200,lab.owner)).size());
        assertFalse(jobs.run(id,false));
        assertTrue(jobs.run(id,true));
        assertTrue(jobs.run(id,true));
        assertEquals(1,read(call(get(path+"/notifications"),200,lab.owner)).size());
        db.update("update jobs set lease_until=now()+interval '5 minutes',next_due=now() where id=?",id);
        assertFalse(jobs.run(id,true));
        db.update("update jobs set enabled=false where id=?",id);
    }

    @Test void reportsUseStoredUtcDataAndEscapeCells() throws Exception {
        var lab=lab();
        var workspace=UUID.fromString(lab.root.substring(lab.root.lastIndexOf('/')+1));
        for(int ms:List.of(10,30))
            db.update("insert into executions select gen_random_uuid(),workspace_id,actor,'GET',200,?,10,null,'2024-01-01T12:00Z' from tenant_activity where workspace_id=? limit 1",ms,workspace);
        db.update("insert into suite_runs select gen_random_uuid(),workspace_id,actor,'Demo','2024-01-01T12:00Z',10,5,3,1,1,'[]'::jsonb from tenant_activity where workspace_id=? limit 1",workspace);
        db.update("insert into tenant_activity(organization_id,workspace_id,actor,action,detail,occurred_at) select organization_id,workspace_id,actor,'DEMO','=2+2','2024-01-01T12:00Z' from tenant_activity where workspace_id=? limit 1",workspace);
        db.update("insert into jobs(id,workspace_id,actor,name,definition,interval_seconds,enabled) select gen_random_uuid(),workspace_id,actor,'Demo','{\"kind\":\"HEALTH\"}'::jsonb,60,false from tenant_activity where workspace_id=? limit 1",workspace);
        for(boolean ok:List.of(true,false))
            db.update("insert into job_runs select gen_random_uuid(),id,'2024-01-01T12:00Z',40,200,?,'demo',1 from jobs where workspace_id=?",ok,workspace);
        String path=lab.root+"/reports";
        String period="?from=2024-01-01&to=2024-01-01";
        var data=read(call(get(path+period),200,lab.developer));
        assertEquals(2,data.at("/requests/0/requests").asInt());
        assertEquals(20,data.at("/requests/0/p50_ms").asDouble(),0.001);
        assertEquals(29,data.at("/requests/0/p95_ms").asDouble(),0.001);
        assertEquals(75,data.at("/tests/0/pass_rate").asInt());
        assertEquals(50,data.at("/health/0/availability").asInt());
        assertTrue(call(get(path+"/csv"+period),200,lab.owner).getContentAsString().contains("'=2+2"));
        assertEquals(0,read(call(get(path+period.replace("2024","2023")),200,lab.owner)).at("/requests/0/requests").asInt());
    }

    @Test void executionFeaturesRequireCorrectOrganization() throws Exception {
        var lab=lab();
        String wrong=lab.root.replaceFirst("organizations/[^/]+","organizations/"+UUID.randomUUID());
        for(String suffix:List.of("/executions","/library","/library/history","/suites","/suites/history",
                "/jobs","/jobs/notifications","/reports?from=2026-01-01&to=2026-01-02",
                "/reports/csv?from=2026-01-01&to=2026-01-02")) {
            call(get(wrong+suffix),404,lab.owner);
            call(get(lab.root+suffix),401);
        }
    }

    String upload(Lab lab,String name) throws Exception {
        var data=Map.of("label",name,"notes","demo","document",fixture(name));
        var result=read(call(write(post(lab.api+"/versions"),data),201,lab.developer));
        assertEquals(64,result.get("checksum").asText().length());
        return result.get("id").asText();
    }

    private JsonNode ci(String url,String token,String candidate,int status) throws Exception {
        return read(call(post(url).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(fixture(candidate))).header("X-Nexus-Token",token),status));
    }

    @Test void releaseDecisionsAndScopedCredentials() throws Exception {
        Lab lab=lab();
        String versions=lab.api+"/versions/";
        String baseline=upload(lab,"v1"), breaking=upload(lab,"v2-breaking"), deprecated=upload(lab,"v1-deprecated");
        String tokens=lab.api+"/tokens";
        var issue=Map.of("name","Pipeline","days",7);
        call(write(post(tokens),issue),403,lab.developer);
        var key=read(call(write(post(tokens),issue),200,lab.owner));
        String secret=key.get("token").asText();
        String workspace=lab.root.substring(lab.root.lastIndexOf('/')+1);
        String ci=API+"/ci/workspaces/"+workspace+"/apis/"+lab.id+"/check";
        assertFalse(read(call(get(tokens),200,lab.owner)).toString().contains(secret));
        assertNotEquals(secret,db.queryForObject("select digest from integration_tokens where id=?",String.class,
                UUID.fromString(key.get("id").asText())));
        ci(ci,"bad","v1",401);
        ci(ci.replace(lab.id,UUID.randomUUID().toString()),secret,"v1",401);
        ci(ci.replace(workspace,UUID.randomUUID().toString()),secret,"v1",401);
        assertEquals("REVIEW_REQUIRED",ci(ci,secret,"v1",200).get("decision").asText());
        call(write(post(versions+baseline+"/promote"),Map.of()),200,lab.owner);
        assertEquals("PASS",ci(ci,secret,"v1-compatible",200).get("decision").asText());
        assertEquals("REVIEW_REQUIRED",ci(ci,secret,"v1-review",200).get("decision").asText());
        var blocked=ci(ci,secret,"v2-breaking",200);
        assertEquals("FAIL",blocked.get("decision").asText());
        assertEquals("email",blocked.at("/impact/comparison/findings/0/field").asText());
        call(write(post(versions+breaking+"/promote"),Map.of()),409,lab.owner);
        assertEquals("FAIL",read(call(get(lab.api+"/checks"),200,lab.owner)).at("/0/decision").asText());
        assertEquals(baseline,read(call(get(lab.registry),200,lab.owner)).at("/0/baselineId").asText());

        String evidence=lab.api+"/evidence";
        var exception=Map.of("kind","EXCEPTION","reason","Approved transition","days",1,"candidate",breaking);
        call(write(post(evidence),exception),403,lab.developer);
        call(write(post(evidence),Map.of("kind","EXCEPTION","reason"," ","days",0,"candidate",breaking)),400,lab.owner);
        call(write(post(evidence),exception),200,lab.owner);
        assertEquals("PASS",ci(ci,secret,"v2-breaking",200).get("decision").asText());
        db.update("update release_evidence set expires_at=now()-interval '1 second' where api_id=?",UUID.fromString(lab.id));
        assertEquals("FAIL",ci(ci,secret,"v2-breaking",200).get("decision").asText());
        assertEquals("REVIEW_REQUIRED",ci(ci,secret,"v1-deprecated",200).get("decision").asText());
        call(write(post(evidence),Map.of("kind","MIGRATION_PLAN","reason","Move to /v2","candidate",deprecated)),200,lab.owner);
        assertEquals("PASS",ci(ci,secret,"v1-deprecated",200).get("decision").asText());
        call(write(post(evidence),exception),200,lab.owner);
        call(write(post(versions+deprecated+"/promote"),Map.of()),200,lab.owner);
        assertEquals("FAIL",ci(ci,secret,"v2-breaking",200).get("decision").asText());
        call(write(delete(tokens+"/"+key.get("id").asText()),Map.of()),200,lab.owner);
        ci(ci,secret,"v1",401);
        var expired=read(call(write(post(tokens),issue),200,lab.owner));
        db.update("update integration_tokens set expires_at=now()-interval '1 second' where id=?",
                UUID.fromString(expired.get("id").asText()));
        ci(ci,expired.get("token").asText(),"v1",401);
    }

    @Test void storedImpactAndCoverage() throws Exception {
        Lab lab=lab();
        String first=upload(lab,"v1"), second=upload(lab,"v2-breaking");
        String reports=lab.api+"/comparisons";
        var pair=Map.of("baseline",first,"candidate",second);
        var initial=read(call(write(post(reports),pair),200,lab.developer));
        assertEquals(1,initial.at("/result/unknown").size());
        for(String name:List.of("Accounts","Billing","Notifications")){
            String consumer=read(call(write(post(lab.registry+"/consumers"),
                    Map.of("name",name,"owner","Team "+name)),200,lab.developer)).get("id").asText();
            boolean broad=name.equals("Billing");
            var mapping=Map.of("consumerId",consumer,"kind",broad?"ENDPOINT":"RESPONSE_FIELD",
                    "path","/users/me","method",broad?"":"GET","location",broad?"":"response",
                    "field",broad?"":name.equals("Accounts")?"email":"id","status",broad?"":"200");
            call(write(post(lab.api+"/dependencies"),mapping),200,lab.developer);
            call(write(post(lab.api+"/dependencies"),mapping),409,lab.developer);
        }
        var result=read(call(write(post(reports),pair),200,lab.developer));
        assertEquals(2,result.at("/result/matches").size());
        assertEquals("EXACT",result.at("/result/matches/0/confidence").asText());
        assertEquals("Accounts",result.at("/result/matches/0/consumer").asText());
        assertEquals("POSSIBLE",result.at("/result/matches/1/confidence").asText());
        assertEquals("Billing",result.at("/result/matches/1/consumer").asText());
        assertEquals(result,read(call(get(reports+"/"+result.get("id").asText()),200,lab.developer)));
        assertEquals(initial,read(call(get(reports+"/"+initial.get("id").asText()),200,lab.developer)));
        call(write(post(reports),Map.of("baseline",first,"candidate",first)),400,lab.owner);
        var foreign=lab();
        assertTrue(read(call(get(lab.root+"/jobs/notifications"),200,lab.owner)).toString().contains("Breaking change"));
        call(get(foreign.api+"/comparisons/"+result.get("id").asText()),404,lab.owner);
        call(write(post(foreign.api+"/comparisons"),pair),404,lab.owner);
    }

    @Test void immutableRegistry() throws Exception {
        Lab lab=lab();
        var preview=read(call(write(post(lab.api+"/preview"),fixture("v1")),200,lab.developer));
        assertEquals("GET",preview.at("/operations/0/method").asText());
        var simple=Map.of("format","JSON","source","{\"openapi\":\"3.0.3\",\"info\":{\"title\":\"Test\",\"version\":\"1\"},\"paths\":{}}");
        call(write(post(lab.api+"/preview"),simple),200,lab.owner);
        call(write(post(lab.api+"/preview"),Map.of("format","JSON","source","{")),400,lab.owner);
        String first=upload(lab,"v1");
        String promote=lab.api+"/versions/"+first+"/promote";
        call(write(post(promote),Map.of()),403,lab.developer);
        assertTrue(read(call(get(lab.registry),200,lab.owner)).at("/0/baselineId").isNull());
        call(write(post(promote),Map.of()),200,lab.owner);
        upload(lab,"v2-breaking");
        assertEquals(first,read(call(get(lab.registry),200,lab.owner)).at("/0/baselineId").asText());
        assertEquals(2,read(call(get(lab.api+"/versions"),200,lab.developer)).size());
        for(String statement:List.of("delete from api_versions where id=?","update api_versions set label='changed' where id=?")) {
            assertThrows(org.springframework.dao.DataAccessException.class,()->db.update(statement,UUID.fromString(first)));
        }
        assertEquals(fixture("v1").get("source"),read(call(get(lab.api+"/versions/"+first),200,lab.owner)).get("source").asText());
        call(get(lab.registry.replaceFirst("workspaces/[^/]+","workspaces/"+UUID.randomUUID())+"/"+lab.id+"/versions"),404,lab.owner);
    }

    @Test void organizationInvitationLifecycle() throws Exception {
        String email = viewer();
        String owner = bearer(login(ADMIN, PASS, 200));
        String guest = bearer(login(email, PASS, 200));
        String org = API + "/organizations/" + read(call(write(post(API + "/organizations"),
                Map.of("name", "Testing")), 201, owner)).get("id").asText();
        String invitations = org + "/invitations";
        String accept = API + "/invitations/accept";
        var input = Map.of("email", email, "role", "MEMBER");
        var invalid = Map.of("email", email, "role", "SUPER_ADMIN");
        call(write(post(invitations), invalid), 403, owner);
        call(write(post(invitations), Map.of("email","unknown@example.invalid","role","MEMBER")), 400, owner);
        for (String phase : List.of("expired", "cancelled", "declined", "accepted")) {
            String invitationId = read(call(write(post(invitations), input), 200, owner))
                    .get("id").asText();
            JsonNode pending = read(call(get(invitations), 200, owner));
            assertEquals("PENDING", pending.get(0).get("status").asText());
            assertEquals(invitationId, read(call(get(API+"/invitations"),200,guest)).get(0).get("id").asText());
            call(write(post(API+"/invitations/decline"), Map.of("id",invitationId)),404,owner);
            UUID id = UUID.fromString(pending.get(0).get("id").asText());
            call(write(post(invitations), input), 409, owner);
            if (phase.equals("expired")) {
                assertTrue(db.queryForObject("""
                        select expires_at between now()+interval '47 hours' and now()+interval '48 hours'
                        from invitations where id=?
                        """, Boolean.class, id));
                db.update("update invitations set expires_at=now()-interval '1 minute' where id=?", id);
            } else if (phase.equals("declined")) {
                call(write(post(API+"/invitations/decline"), Map.of("id",invitationId)),204,guest);
                assertTrue(read(call(get(API+"/invitations"),200,guest)).isEmpty());
            } else if (phase.equals("cancelled")) {
                call(write(delete(invitations + "/" + id), Map.of()), 204, owner);
            }
            call(write(post(accept), Map.of("id",invitationId)), phase.equals("accepted") ? 200 : 404, guest);
        }
        String spaces = org + "/workspaces";
        call(write(post(spaces), Map.of("name","Restricted")), 201, owner);
        assertTrue(read(call(get(spaces), 200, guest)).isEmpty());
        String guestId = read(call(get(API + "/me"), 200, guest)).get("id").asText();
        call(write(patch(org + "/members/" + guestId), Map.of("role","ORGANIZATION_ADMIN")), 204, owner);
        assertEquals(1, read(call(get(spaces), 200, guest)).size());
        call(write(delete(org + "/members/" + guestId), Map.of()), 403, guest);
        call(write(patch(org), Map.of("name","Renamed")), 200, guest);
        assertFalse(read(call(get(org + "/activity"), 200, guest)).isEmpty());
    }

    MockHttpServletResponse call(MockHttpServletRequestBuilder request, int expected, String bearer) throws Exception {
        return call(request.header("Authorization", bearer), expected);
    }

    @Test void workspaceIsolationAndInvitations() throws Exception {
        String first = viewer(), second = viewer();
        String admin = bearer(login(first, PASS, 200));
        String other = bearer(login(second, PASS, 200));
        var name = Map.of("name", "Nexus Lab");
        String orgs = API + "/organizations";
        String org = orgs + "/" + read(call(write(post(orgs), name)
                .header("Authorization", admin), 201)).get("id").asText();
        String spaces = org + "/workspaces";
        String w1 = spaces + "/" + read(call(write(post(spaces), name)
                .header("Authorization", admin), 201)).get("id").asText();
        String w2 = spaces + "/" + read(call(write(post(spaces), Map.of("name","Private"))
                .header("Authorization", admin), 201)).get("id").asText();
        call(get(spaces).header("Authorization", other), 404);
        var invite = Map.of("email", second, "role", "WORKSPACE_ADMIN");
        var invitationId = read(call(write(post(w1 + "/invitations"), invite)
                .header("Authorization", admin), 200)).get("id").asText();
        String accept = API + "/invitations/accept";
        var payload = Map.of("id", invitationId);
        call(write(post(accept), payload).header("Authorization", admin), 404);
        call(write(post(accept), payload).header("Authorization", other), 200);
        call(write(post(accept), payload).header("Authorization", other), 404);
        assertEquals(1, read(call(get(spaces).header("Authorization", other), 200)).size());
        call(get(w1 + "/members").header("Authorization", other), 200);
        call(get(w1 + "/activity").header("Authorization", other), 200);
        call(write(patch(w1), Map.of("name","Updated")).header("Authorization", other), 200);
        call(get(w2 + "/members").header("Authorization", other), 404);
        call(get(w2 + "/activity").header("Authorization", other), 404);
        call(write(patch(w2), name).header("Authorization", other), 404);
        call(write(post(w2 + "/invitations"), invite).header("Authorization", other), 404);
        call(write(patch(org), name).header("Authorization", other), 403);
        call(get(org + "/members").header("Authorization", other), 403);
        call(write(post(w1 + "/invitations"), invite).header("Authorization", other), 403);
        String id = read(call(get(API + "/me").header("Authorization", other), 200)).get("id").asText();
        call(write(patch(w1 + "/members/" + id), Map.of("role","VIEWER")).header("Authorization", admin), 204);
        call(write(patch(w1), name).header("Authorization", other), 403);
        call(write(delete(org + "/members/" + id), Map.of()).header("Authorization", admin), 204);
        call(get(w1 + "/members").header("Authorization", other), 404);
    }

    @Autowired com.apinexus.server.security.outbound.Destination destination;

    @Test void trustedLocalApis() throws Exception {
        String path = API + "/admin/local-apis";
        String admin = bearer(login(ADMIN, PASS, 200));
        String reader = bearer(login(viewer(), PASS, 200));
        var origin = "http://localhost:54321";
        var uri = java.net.URI.create(origin + "/products");
        var data = Map.of("name","Products","origin",origin);
        call(get(path),403,reader);
        call(write(post(path),data),403,reader);
        for (var invalid : List.of("http://localhost:65536","http://localhost:5000/path",
                "http://localhost:5000@evil.invalid","http://10.0.0.1:5000","http://127.0.0.2:5000"))
            call(write(post(path),Map.of("name","Bad","origin",invalid)),400,admin);
        assertThrows(IllegalArgumentException.class, () -> destination.resolve(uri));
        var id = read(call(write(post(path),data),201,admin)).get("id").asText();
        call(write(post(path),data),409,admin);
        assertTrue(read(call(get(path),200,admin)).get("entries").toString().contains(origin));
        assertEquals("127.0.0.1",destination.resolve(uri)[0].getHostAddress());
        call(write(delete(path+"/"+id),Map.of()),403,reader);
        call(write(delete(path+"/"+id),Map.of()),204,admin);
        assertThrows(IllegalArgumentException.class, () -> destination.resolve(uri));
    }

    @Test void validationAndPublicRoutes() throws Exception {
        call(get("/actuator/health"), 200);
        assertTrue(read(call(get("/v3/api-docs"), 200)).path("paths").has(API + "/me"));
        call(get(API + "/me"), 401);
        var error = call(write(post(AUTH + "/register"), Map.of("role","SUPER_ADMIN"))
                .header("X-Correlation-ID", "demo-1"), 400);
        assertEquals("demo-1", read(error).get("correlationId").asText());
        call(post(AUTH + "/login"), 403);
        call(get(AUTH + "/csrf").header("Origin","https://other.invalid"), 403);
        call(options(API+"/organizations/example/workspaces/example/library")
                .header("Origin","http://localhost:5173").header("Access-Control-Request-Method","PUT"),200);
    }

    @Test void engineAndSpringdocShareRuntime() throws Exception {
        var root = Path.of("../../mock-specifications/users");
        var format = CompatibilityEngine.Format.YAML;
        var report = new CompatibilityEngine().compare(Files.readAllBytes(root.resolve("demo-baseline.yaml")), format,
                Files.readAllBytes(root.resolve("v2-breaking.yaml")), format);
        assertEquals(ComparisonReport.Decision.FAIL, report.decision());
        assertEquals("email", report.findings().getFirst().field());
    }

    @Test void realHttpSessionRevocation() throws Exception {
        String root = "http://127.0.0.1:" + port + API;
        var body = HttpResponse.BodyHandlers.ofString();
        try (var client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build()) {
            var first = client.send(HttpRequest.newBuilder(URI.create(root + "/auth/csrf")).build(), body);
            assertEquals(200, first.statusCode());
            String header = json.readTree(first.body()).get("token").asText();
            var credentials = json.writeValueAsString(Map.of("email", ADMIN, "password", PASS));
            var signed = client.send(HttpRequest.newBuilder(URI.create(root + "/auth/login"))
                    .header("X-XSRF-TOKEN", header).header("Content-Type","application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(credentials)).build(), body);
            assertEquals(200, signed.statusCode());
            String access = "Bearer " + json.readTree(signed.body()).get("accessToken").asText();
            var list = HttpRequest.newBuilder(URI.create(root + "/me/sessions"))
                    .header("Authorization", access).build();
            var sessions = client.send(list, body);
            assertEquals(200, sessions.statusCode());
            var claims = json.readTree(Base64.getUrlDecoder().decode(access.split("[.]")[1]));
            assertEquals(600, claims.get("exp").asLong() - claims.get("iat").asLong());
            String sid = claims.get("sid").asText();
            assertTrue(sessions.body().contains(sid));
            var revoked = client.send(HttpRequest.newBuilder(URI.create(root + "/me/sessions/" + sid))
                    .header("Authorization", access).header("X-XSRF-TOKEN", header).DELETE().build(), body);
            assertEquals(204, revoked.statusCode());
            assertEquals(401, client.send(list, body).statusCode());
        }
    }
}
