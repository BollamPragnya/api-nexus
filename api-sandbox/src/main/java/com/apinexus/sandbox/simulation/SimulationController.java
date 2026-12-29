package com.apinexus.sandbox.simulation;

import com.apinexus.sandbox.config.SandboxStore;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Semaphore;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1")
class SimulationController {
    private static final Set<Integer> ERRORS = Set.of(400, 401, 403, 404, 429, 500);
    private final Semaphore delays = new Semaphore(8);
    private final SandboxStore store;

    SimulationController(SandboxStore store) {
        this.store = store;
    }

    @PostMapping("/reset")
    @ResponseStatus(NO_CONTENT)
    void reset() {
        store.reset();
    }

    @GetMapping("/simulate/{status}")
    ResponseEntity<?> error(@PathVariable int status) {
        if (!ERRORS.contains(status)) throw new ResponseStatusException(BAD_REQUEST);
        var response = ResponseEntity.status(status);
        if (status == 429) response.header("Retry-After", "1");
        return response.body(Map.of("status", status, "message", "Simulated error"));
    }

    @GetMapping("/simulate/empty")
    @ResponseStatus(NO_CONTENT)
    void empty() {}

    @GetMapping(value = "/simulate/invalid-json", produces = "application/json")
    String malformed() {
        return "{\"incomplete\":";
    }

    @GetMapping("/simulate/delay")
    Map<String, Integer> delay(@RequestParam int ms) {
        if (ms < 0 || ms > 5000) throw new ResponseStatusException(BAD_REQUEST);
        if (!delays.tryAcquire()) throw new ResponseStatusException(TOO_MANY_REQUESTS);
        try {
            Thread.sleep(ms);
            return Map.of("delayMs", ms);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(SERVICE_UNAVAILABLE);
        } finally {
            delays.release();
        }
    }
}
