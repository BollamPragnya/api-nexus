package com.apinexus.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static com.apinexus.engine.CompatibilityEngine.Format.YAML;
import static com.apinexus.engine.ComparisonReport.Decision.*;
import static com.apinexus.engine.ComparisonReport.Severity.*;
import static org.junit.jupiter.api.Assertions.*;

class SandboxFixtureTest {
    private final CompatibilityEngine engine = new CompatibilityEngine();

    @ParameterizedTest
    @CsvSource({"users,email,v1-deprecated", "sandbox/users,email,v2-deprecated",
            "products,priceCents,v2-deprecated", "orders,quantity,v2-deprecated"})
    void compareSyntheticVariants(String resource, String removed, String deprecated) throws IOException {
        Path dir = Path.of("..", "..", "mock-specifications", resource);
        byte[] base = Files.readAllBytes(dir.resolve("v1.yaml"));
        assertTrue(engine.compare(base, YAML, base, YAML).findings().isEmpty());
        var added = engine.compare(base, YAML, Files.readAllBytes(dir.resolve("v1-compatible.yaml")), YAML);
        assertEquals(PASS, added.decision());
        assertTrue(added.findings().stream().anyMatch(f ->
                f.severity() == COMPATIBLE && f.rule().equals("response.property.added")));
        var breaking = engine.compare(base, YAML, Files.readAllBytes(dir.resolve("v2-breaking.yaml")), YAML);
        assertEquals(FAIL, breaking.decision());
        assertTrue(breaking.findings().stream().anyMatch(f ->
                f.severity() == BREAKING && f.field().endsWith(removed)));
        var warning = engine.compare(base, YAML, Files.readAllBytes(dir.resolve(deprecated + ".yaml")), YAML);
        assertEquals(PASS, warning.decision());
        assertTrue(warning.findings().stream().anyMatch(f ->
                f.severity() == WARNING && f.rule().equals("deprecation")));
    }
}
