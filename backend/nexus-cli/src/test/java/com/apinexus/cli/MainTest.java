package com.apinexus.cli;

import java.io.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MainTest {
    private static final String BASE = "../../mock-specifications/users/demo-baseline.yaml";

    @Test void usageAndInputErrors() {
        var errors = new ByteArrayOutputStream();
        var err = new PrintStream(errors);
        assertEquals(1, Main.run(new String[0], System.out, err));
        assertTrue(errors.toString().contains("--baseline"));
        for (String file : new String[]{"absent.yaml", "invalid.txt", "../../mock-specifications/invalid/malformed.json"}) {
            assertEquals(1, Main.run(new String[]{"compare", "--baseline", BASE, "--candidate", file}, System.out, err));
        }
    }

    @Test void humanReport() {
        var output = new ByteArrayOutputStream();
        assertEquals(2, Main.run(new String[]{"compare", "--baseline", BASE, "--candidate",
                "../../mock-specifications/users/v2-breaking.yaml"}, new PrintStream(output), System.err));
        assertTrue(output.toString().contains("BREAKING response.property.removed"));
    }

    @Test void jsonReport() {
        var output = new ByteArrayOutputStream();
        assertEquals(0, Main.run(new String[]{"compare", "--baseline", BASE, "--candidate", BASE, "--json"},
                new PrintStream(output), System.err));
        assertTrue(output.toString().contains("PASS"));
    }
}
