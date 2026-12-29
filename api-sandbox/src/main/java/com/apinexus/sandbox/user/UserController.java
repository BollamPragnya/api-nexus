package com.apinexus.sandbox.user;

import com.apinexus.sandbox.config.SandboxStore;
import com.apinexus.sandbox.config.SandboxStore.Row;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1/users")
class UserController {
    private final SandboxStore store;

    UserController(SandboxStore store) {
        this.store = store;
    }

    @GetMapping
    List<Row<User>> list() {
        return store.users.list();
    }

    @GetMapping("/{id}")
    Row<User> get(@PathVariable int id) {
        return store.users.get(id);
    }

    @PostMapping
    @ResponseStatus(CREATED)
    Row<User> create(@Valid @RequestBody User body) {
        return store.users.save(null, body);
    }

    @PutMapping("/{id}")
    Row<User> update(@PathVariable int id, @Valid @RequestBody User body) {
        return store.users.save(id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(NO_CONTENT)
    void delete(@PathVariable int id) {
        store.users.delete(id);
    }
}
