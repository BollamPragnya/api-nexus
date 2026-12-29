package com.apinexus.sandbox.product;

import com.apinexus.sandbox.config.SandboxStore;
import com.apinexus.sandbox.config.SandboxStore.Row;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1/products")
class ProductController {
    private final SandboxStore store;

    ProductController(SandboxStore store) {
        this.store = store;
    }

    @GetMapping
    List<Row<Product>> list() {
        return store.products.list();
    }

    @GetMapping("/{id}")
    Row<Product> get(@PathVariable int id) {
        return store.products.get(id);
    }

    @PostMapping
    @ResponseStatus(CREATED)
    Row<Product> create(@Valid @RequestBody Product body) {
        return store.products.save(null, body);
    }

    @PutMapping("/{id}")
    Row<Product> update(@PathVariable int id, @Valid @RequestBody Product body) {
        return store.products.save(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(NO_CONTENT)
    void delete(@PathVariable int id) {
        store.products.delete(id);
    }
}
