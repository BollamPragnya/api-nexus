package com.apinexus.sandbox;

import com.apinexus.sandbox.config.SandboxStore;
import com.apinexus.sandbox.product.Product;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class SandboxStoreTest {
    @Test void resetRestoresSequenceAndSnapshotsAreStable() {
        var store = new SandboxStore();
        var snapshot = store.products.list();
        var product = new Product("Orbit pen", 20);
        assertEquals(2, store.products.save(null, product).id());
        assertEquals(1, snapshot.size());
        store.reset();
        assertEquals(snapshot, store.products.list());
        assertEquals(2, store.products.save(null, product).id());
    }

    @Test void onlyLatestLoginRemainsActive() {
        var store = new SandboxStore();
        var first = store.login("orbit@example.invalid", "demo-only");
        var second = store.login("orbit@example.invalid", "demo-only");
        assertThrows(ResponseStatusException.class, () -> store.profile("Bearer " + first));
        assertEquals(1, store.profile("Bearer " + second).id());
    }
}
