package com.apinexus.server.apiregistry;

import com.apinexus.engine.*;
import com.apinexus.server.common.Failure;
import com.apinexus.server.workspace.WorkspaceService;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional
public class RegistryService {
    public record Scope(UUID org, UUID workspace, UUID actor) {}
    public record Api(UUID id, String name, String description, String owner, String baseUrl, String status,
                      Instant deprecatedAt, UUID baselineId) {}
    public record Metadata(@NotBlank @Size(max=100) String name, @NotNull @Size(max=1000) String description,
                           @NotBlank @Size(max=120) String owner, @NotBlank @Size(max=500) String baseUrl,
                           @NotNull @Pattern(regexp="DRAFT|ACTIVE|DEPRECATED|RETIRED") String status) {}
    public record Version(UUID id, String label, String notes, String checksum, String format,
                          UUID uploadedBy, Instant uploadedAt) {}
    public record Document(@NotNull CompatibilityEngine.Format format, @NotBlank @Size(max=1048576) String source) {
        public byte[] bytes() { return source.getBytes(StandardCharsets.UTF_8); }
    }
    public record Candidate(@NotBlank @Size(max=64) String label, @NotNull @Size(max=2000) String notes,
                            @NotNull @jakarta.validation.Valid Document document) {}

    private final JdbcClient db;
    private final WorkspaceService spaces;
    RegistryService(JdbcClient db, WorkspaceService spaces) { this.db=db; this.spaces=spaces; }

    public void read(Scope s) { spaces.require(s.org, s.workspace, s.actor); }
    public void analyze(Scope s) { spaces.require(s.org,s.workspace,s.actor,"DEVELOPER","QA_ENGINEER","WORKSPACE_ADMIN","ORGANIZATION_ADMIN"); }
    public void write(Scope s) { spaces.require(s.org, s.workspace, s.actor, "ORGANIZATION_ADMIN","WORKSPACE_ADMIN","DEVELOPER"); }
    public void admin(Scope s) { spaces.require(s.org, s.workspace, s.actor, "ORGANIZATION_ADMIN","WORKSPACE_ADMIN"); }
    public void event(Scope s, String action, String detail) { spaces.record(s.org,s.workspace,s.actor,action,detail); }
    public static Failure missing() { return new Failure(NOT_FOUND, "Resource unavailable"); }
    private static final String APIS = """
            select id,name,description,owner,base_url,status,deprecated_at,baseline_id
            from api_registry where workspace_id=?
            """;
    List<Api> list(Scope s) {
        read(s);
        return db.sql(APIS+" order by lower(name)").param(s.workspace).query(Api.class).list();
    }

    public Api get(Scope s, UUID id) {
        read(s);
        return db.sql(APIS+" and id=?").params(s.workspace,id).query(Api.class).optional().orElseThrow(RegistryService::missing);
    }

    Api save(Scope s, UUID id, Metadata m) {
        write(s);
        try {
            URI uri=URI.create(m.baseUrl);
            if (uri.getHost()==null || uri.getUserInfo()!=null || uri.getFragment()!=null || uri.getQuery()!=null
                    || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    || uri.getPort()>65535 || uri.getPort()==0) throw new IllegalArgumentException();
        } catch (IllegalArgumentException ex) {
            throw new Failure(BAD_REQUEST,"Provide an HTTP(S) base URL without credentials, query or fragment");
        }
        boolean create=id==null;
        if (create) id=UUID.randomUUID();
        else get(s,id);
        try {
            if (create) db.sql("""
                    insert into api_registry(id,workspace_id,name,description,owner,base_url,status,deprecated_at)
                    values (?,?,?,?,?,?,?,case when ?='DEPRECATED' then now() end)
                    """).params(id,s.workspace,m.name.strip(),m.description,m.owner.strip(),m.baseUrl,m.status,m.status).update();
            else db.sql("""
                    update api_registry set name=?,description=?,owner=?,base_url=?,status=?,
                    deprecated_at=case when ?='DEPRECATED' then coalesce(deprecated_at,now()) else deprecated_at end
                    where workspace_id=? and id=?
                    """).params(m.name.strip(),m.description,m.owner.strip(),m.baseUrl,m.status,m.status,s.workspace,id).update();
        } catch (DuplicateKeyException e) { throw new Failure(CONFLICT,"API name already exists"); }
        event(s,create?"API_REGISTERED":"API_UPDATED",m.name+" · "+m.status);
        return get(s,id);
    }

    public static ContractPreview validate(Document document) {
        try { return ContractPreview.inspect(document.bytes(), document.format); }
        catch (IllegalArgumentException ex) { throw new Failure(BAD_REQUEST,ex.getMessage()); }
    }

    ContractPreview preview(Scope s, UUID api, Document input) {
        write(s);
        get(s,api);
        return validate(input);
    }

    List<Version> versions(Scope s, UUID id) {
        get(s,id);
        return db.sql("""
                select id,label,notes,checksum,format,uploaded_by,uploaded_at from api_versions
                where workspace_id=? and api_id=? order by uploaded_at desc,id
                """).params(s.workspace,id).query(Version.class).list();
    }

    public Document document(Scope s, UUID api, UUID version) {
        read(s);
        return db.sql("select format,source from api_versions where workspace_id=? and api_id=? and id=?")
                .params(s.workspace,api,version).query(Document.class).optional().orElseThrow(RegistryService::missing);
    }

    public static String digest(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch(NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    Version upload(Scope s, UUID api, Candidate c) {
        preview(s,api,c.document);
        String checksum=digest(c.document.bytes());
        try {
            var result=db.sql("""
                    insert into api_versions(id,workspace_id,api_id,label,notes,checksum,format,source,uploaded_by)
                    values (?,?,?,?,?,?,?,?,?) returning id,label,notes,checksum,format,uploaded_by,uploaded_at
                    """).params(UUID.randomUUID(),s.workspace,api,c.label.strip(),c.notes,checksum,c.document.format.name(),
                    c.document.source,s.actor).query(Version.class).single();
            event(s,"VERSION_IMPORTED",api+" · "+result.label);
            return result;
        } catch(DuplicateKeyException ex) { throw new Failure(CONFLICT,"Version label already exists"); }
    }

}
