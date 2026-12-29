package com.apinexus.server.collection;

import com.apinexus.server.apiregistry.RegistryService;
import com.apinexus.server.common.Failure;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LibraryPrivacyTest {
    @ParameterizedTest
    @ValueSource(strings={"bearer","api-key","Authorization","access_token","password"})
    void credentialFieldsNeverReachPublicDocumentStorage(String key) {
        var db = mock(JdbcClient.class);
        var service = new CollectionsApi(mock(RegistryService.class),null,null,db,new ObjectMapper());
        var scope = new RegistryService.Scope(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID());
        var input = new CollectionsApi.Document(1,"environment","QA",Map.of(key,"synthetic"),List.of());
        var caught = assertThrows(Failure.class,()->service.save(scope,input));
        assertEquals(400,caught.status.value());
        verifyNoInteractions(db);
    }
}
