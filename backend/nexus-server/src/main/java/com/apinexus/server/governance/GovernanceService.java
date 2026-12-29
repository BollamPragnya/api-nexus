package com.apinexus.server.governance;

import com.apinexus.server.apiregistry.RegistryService;
import com.apinexus.server.apiregistry.RegistryService.*;
import com.apinexus.server.common.Failure;
import com.apinexus.server.impact.*;
import com.apinexus.server.governance.ReleasePolicy.Verdict;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional
class GovernanceService {
    record EvidenceInput(@NotNull UUID candidate, @NotNull @Pattern(regexp="EXCEPTION|MIGRATION_PLAN") String kind,
                         @NotBlank @Size(max=1500) String reason, @Min(1) @Max(30) Integer days) {}
    record Evidence(UUID baseline,UUID candidate,String kind,String reason,Instant expiresAt,UUID actor) {}
    record TokenInput(@NotBlank @Size(max=80) String name,@NotNull @Min(1) @Max(90) Integer days) {}
    record Issued(UUID id,String token) {}
    record Token(UUID id,String name,Instant expiresAt,Instant revokedAt) {}
    record Grant(UUID id,UUID organizationId,UUID issuer) {}
    record Result(UUID id,UUID baseline,UUID candidate,String checksum,String decision,String reason,Impact impact) {}
    record Entry(UUID id,UUID baseline,UUID candidate,String checksum,UUID actor,UUID tokenId,
                 String action,String decision,String reason,Instant checkedAt) {}

    private final RegistryService registry;
    private final AnalysisService analysis;
    private final JdbcClient db;
    private static final SecureRandom RANDOM = new SecureRandom();

    GovernanceService(RegistryService registry,AnalysisService analysis,JdbcClient db) {
        this.registry=registry; this.analysis=analysis; this.db=db;
    }

    List<Token> tokens(Scope s,UUID api) {
        registry.admin(s);
        registry.get(s,api);
        return db.sql("""
                select id,name,expires_at,revoked_at from integration_tokens
                where workspace_id=? and api_id=? order by expires_at desc
                """).params(s.workspace(),api).query(Token.class).list();
    }

    Issued issue(Scope s,UUID api,TokenInput input) {
        registry.admin(s);
        registry.get(s,api);
        byte[] random=new byte[32];
        RANDOM.nextBytes(random);
        String token="nx_"+Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        UUID id=UUID.randomUUID();
        db.sql("""
                insert into integration_tokens(id,workspace_id,api_id,issuer,name,digest,expires_at)
                values (?,?,?,?,?,?,now()+make_interval(days=>?))
                """).params(id,s.workspace(),api,s.actor(),input.name.strip(),hash(token),input.days).update();
        registry.event(s,"CI_TOKEN_CREATED",api+" · "+id);
        return new Issued(id,token);
    }

    private static String hash(String token) { return RegistryService.digest(token.getBytes(StandardCharsets.US_ASCII)); }

    void revoke(Scope s,UUID api,UUID id) {
        registry.admin(s);
        int count=db.sql("""
                update integration_tokens set revoked_at=now()
                where workspace_id=? and api_id=? and id=? and revoked_at is null
                """).params(s.workspace(),api,id).update();
        if(count==0) throw RegistryService.missing();
        registry.event(s,"CI_TOKEN_REVOKED",api+" · "+id);
    }

    List<Evidence> evidence(Scope s,UUID api) {
        registry.get(s,api);
        return db.sql("""
                select baseline,candidate,kind,reason,expires_at,actor from release_evidence
                where workspace_id=? and api_id=? order by created_at desc limit 100
                """).params(s.workspace(),api).query(Evidence.class).list();
    }

    void record(Scope s,UUID api,EvidenceInput input) {
        registry.admin(s);
        Api a=registry.get(s,api);
        if(a.baselineId()==null || a.baselineId().equals(input.candidate))
            throw new Failure(CONFLICT,"Select a candidate distinct from the approved baseline");
        if (input.kind.equals("EXCEPTION") != (input.days!=null))
            throw new Failure(BAD_REQUEST,"Only exceptions require an expiry");
        Document candidate=registry.document(s,api,input.candidate);
        db.sql("""
                insert into release_evidence(id,workspace_id,api_id,baseline,candidate,checksum,actor,kind,reason,expires_at)
                values(?,?,?,?,?,?,?,?,?,now()+make_interval(days=>cast(? as integer)))
                """).params(UUID.randomUUID(),s.workspace(),api,a.baselineId(),input.candidate,
                RegistryService.digest(candidate.bytes()),s.actor(),input.kind,input.reason.strip(),input.days).update();
        registry.event(s,input.kind+"_RECORDED",api+" · "+input.candidate);
    }

    List<Entry> checks(Scope s,UUID api) {
        registry.get(s,api);
        return db.sql("""
                select id,baseline,candidate,checksum,actor,token_id,action,decision,reason,checked_at from release_checks
                where workspace_id=? and api_id=? order by checked_at desc limit 100
                """).params(s.workspace(),api).query(Entry.class).list();
    }

    private Grant grant(UUID workspace,UUID api,String digest) {
        return db.sql("""
                select t.id,w.organization_id,t.issuer from integration_tokens t
                join accounts a on a.id=t.issuer and a.active
                join workspaces w on w.id=t.workspace_id
                where t.workspace_id=? and t.api_id=? and t.digest=? and t.revoked_at is null
                and t.expires_at>clock_timestamp()
                """).params(workspace,api,digest).query(Grant.class).optional().orElseThrow(Failure::unauthorized);
    }

    Result ci(UUID workspace,UUID api,String secret,Document candidate) {
        if(secret==null || !secret.matches("nx_[A-Za-z0-9_-]{43}")) throw Failure.unauthorized();
        String digest=hash(secret);
        Grant token=grant(workspace,api,digest);
        Scope s=new Scope(token.organizationId,workspace,token.issuer);
        registry.admin(s);
        // Recheck expiration and revocation under the same lock used by credential changes.
        grant(workspace,api,digest);
        return evaluate(s,api,null,candidate,"CI",token.id);
    }

    Result check(Scope s,UUID api,UUID id) {
        registry.analyze(s);
        return evaluate(s,api,id,registry.document(s,api,id),"CHECK",null);
    }

    Result approve(Scope s,UUID api,UUID id) {
        registry.admin(s);
        Result result=evaluate(s,api,id,registry.document(s,api,id),"APPROVAL",null);
        if (result.decision.equals("PASS")) {
            db.sql("update api_registry set baseline_id=? where workspace_id=? and id=?")
                    .params(id,s.workspace(),api).update();
            registry.event(s,"BASELINE_APPROVED",api+" · "+id);
        }
        return result;
    }

    private Result evaluate(Scope s,UUID api,UUID candidateId,Document candidate,String action,UUID token) {
        Api entry=registry.get(s,api);
        UUID base=entry.baselineId();
        if (base!=null && base.equals(candidateId)) throw new Failure(CONFLICT,"Already the approved baseline");
        String checksum=RegistryService.digest(candidate.bytes());
        Impact impact=null;
        Verdict verdict;
        if (base==null) {
            RegistryService.validate(candidate);
            verdict=action.equals("APPROVAL") ? new Verdict("PASS","Initial baseline approved")
                    : new Verdict("REVIEW_REQUIRED","An administrator must approve the initial baseline");
        } else {
            impact=analysis.evaluate(s,api,base,candidate);
            List<String> evidence=db.sql("""
                    select kind from release_evidence where workspace_id=? and api_id=? and baseline=? and checksum=?
                    and (expires_at is null or expires_at>clock_timestamp())
                    """).params(s.workspace(),api,base,checksum).query(String.class).list();
            verdict=ReleasePolicy.evaluate(impact.comparison(),evidence.contains("EXCEPTION"),evidence.contains("MIGRATION_PLAN"));
        }
        UUID check=UUID.randomUUID();
        db.sql("""
                insert into release_checks(id,workspace_id,api_id,baseline,candidate,checksum,actor,token_id,action,decision,reason)
                values (?,?,?,?,?,?,?,?,?,?,?)
                """).params(check,s.workspace(),api,base,candidateId,checksum,s.actor(),token,action,
                        verdict.decision(),verdict.reason()).update();
        registry.event(s,"RELEASE_"+verdict.decision(),api+" · "+action+" · "+check);
        return new Result(check,base,candidateId,checksum,verdict.decision(),verdict.reason(),impact);
    }
}
