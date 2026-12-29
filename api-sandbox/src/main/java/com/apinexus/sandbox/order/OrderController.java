package com.apinexus.sandbox.order;

import com.apinexus.sandbox.config.SandboxStore;
import com.apinexus.sandbox.config.SandboxStore.Row;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1/orders")
class OrderController {
    private final SandboxStore store;

    OrderController(SandboxStore store) {
        this.store = store;
    }

    @GetMapping
    List<Row<Order>> list() {
        return store.orders.list();
    }

    @GetMapping("/{id}")
    Row<Order> get(@PathVariable int id) {
        return store.orders.get(id);
    }

    @PostMapping
    @ResponseStatus(CREATED)
    Row<Order> create(@Valid @RequestBody Order body) {
        return store.orders.save(null, body);
    }

    @PutMapping("/{id}")
    Row<Order> update(@PathVariable int id, @Valid @RequestBody Order body) {
        return store.orders.save(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(NO_CONTENT)
    void delete(@PathVariable int id) {
        store.orders.delete(id);
    }
}
