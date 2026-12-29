package com.apinexus.server.collection;

import com.apinexus.server.common.Failure;
import java.security.*;
import java.util.*;
import java.nio.ByteBuffer;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.http.HttpStatus.*;

@Component
class Vault {
    private final JdbcClient db;
    private final byte[] key;
    private final SecureRandom random=new SecureRandom();

    Vault(JdbcClient db,@Value("${NEXUS_VAULT_KEY:}") String encoded) {
        this.db=db;
        key=Base64.getDecoder().decode(encoded);
        if(key.length!=0 && key.length!=32) throw new IllegalStateException("Vault requires a 32-byte key");
    }

    void save(UUID workspace,String name,String value) {
        byte[] sealed=transform(workspace,name,value.getBytes(UTF_8),true);
        db.sql("insert into workspace_secrets values(?,?,?) on conflict(workspace_id,name) do update set sealed=excluded.sealed")
                .params(workspace,name,sealed).update();
    }

    String read(UUID workspace,String name) {
        byte[] sealed=db.sql("select sealed from workspace_secrets where workspace_id=? and name=?")
                .params(workspace,name).query(byte[].class).optional()
                .orElseThrow(()->new Failure(BAD_REQUEST,"Missing secret reference"));
        return new String(transform(workspace,name,sealed,false),UTF_8);
    }

    private byte[] transform(UUID workspace,String name,byte[] input,boolean encrypt) {
        if(key.length==0) throw new Failure(SERVICE_UNAVAILABLE,"Configure NEXUS_VAULT_KEY before using secrets");
        try {
            byte[] nonce=new byte[12];
            if(encrypt) random.nextBytes(nonce);
            else System.arraycopy(input,0,nonce,0,12);
            var cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(encrypt?Cipher.ENCRYPT_MODE:Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));
            cipher.updateAAD((workspace+":"+name).getBytes(UTF_8));
            if(!encrypt) return cipher.doFinal(input,12,input.length-12);
            byte[] data=cipher.doFinal(input);
            return ByteBuffer.allocate(data.length+12).put(nonce).put(data).array();
        } catch(GeneralSecurityException ex) { throw new Failure(SERVICE_UNAVAILABLE,"Vault unavailable"); }
    }
}
