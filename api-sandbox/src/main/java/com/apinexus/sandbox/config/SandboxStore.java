package com.apinexus.sandbox.config;

import com.apinexus.sandbox.user.User;
import com.apinexus.sandbox.order.Order;
import com.apinexus.sandbox.product.Product;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.util.*;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Component
public class SandboxStore {
    public record Row<T>(int id, @JsonUnwrapped T data) {}

    public final Table<User> users = new Table<>();
    public final Table<Product> products = new Table<>();
    public final Table<Order> orders = new Table<>();
    private String authorization;

    public SandboxStore() {
        reset();
    }

    public synchronized void reset() {
        authorization = null;
        users.clear();
        products.clear();
        orders.clear();
        users.save(null, new User("Demo Orbit", "orbit@example.invalid"));
        products.save(null, new Product("Lunar notebook", 850));
        orders.save(null, new Order(1, 1, 2));
    }

    public synchronized String login(String email, String password) {
        var account = users.rows.get(1);
        if (account == null || !account.data().email().equals(email) || !"demo-only".equals(password))
            throw new ResponseStatusException(UNAUTHORIZED);
        String token = UUID.randomUUID().toString();
        authorization = "Bearer " + token;
        return token;
    }

    public synchronized Row<User> profile(String header) {
        if (authorization == null || !authorization.equals(header))
            throw new ResponseStatusException(UNAUTHORIZED);
        return users.get(1);
    }

    // One shared lock keeps reference checks and mutations atomic across tables.
    public final class Table<T> {
        private final Map<Integer, Row<T>> rows = new LinkedHashMap<>();
        private int next;

        private Table() {}

        private void clear() {
            rows.clear();
            next = 1;
        }

        public List<Row<T>> list() {
            synchronized (SandboxStore.this) {
                return List.copyOf(rows.values());
            }
        }

        public Row<T> get(int id) {
            synchronized (SandboxStore.this) {
                if (!rows.containsKey(id)) throw new ResponseStatusException(NOT_FOUND);
                return rows.get(id);
            }
        }

        public Row<T> save(Integer id, T value) {
            synchronized (SandboxStore.this) {
                if (id != null) get(id);
                if (value instanceof Order order &&
                        (!users.rows.containsKey(order.userId()) || !products.rows.containsKey(order.productId())))
                    throw new ResponseStatusException(BAD_REQUEST);
                if (value instanceof User user && users.rows.values().stream().anyMatch(row ->
                        !Objects.equals(row.id(), id) && row.data().email().equalsIgnoreCase(user.email())))
                    throw new ResponseStatusException(CONFLICT);
                if (id == null && rows.size() >= 1000) throw new ResponseStatusException(TOO_MANY_REQUESTS);
                var row = new Row<>(id == null ? next++ : id, value);
                rows.put(row.id(), row);
                return row;
            }
        }

        public void delete(int id) {
            synchronized (SandboxStore.this) {
                var value = get(id).data();
                for (var row : orders.rows.values()) {
                    if ((value instanceof User && row.data().userId() == id) ||
                            (value instanceof Product && row.data().productId() == id))
                        throw new ResponseStatusException(CONFLICT);
                }
                if (value instanceof User && id == 1) authorization = null;
                rows.remove(id);
            }
        }
    }
}
