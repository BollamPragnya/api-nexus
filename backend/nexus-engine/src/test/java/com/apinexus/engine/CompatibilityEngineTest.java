package com.apinexus.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static com.apinexus.engine.CompatibilityEngine.Format.*;
import static com.apinexus.engine.ComparisonReport.Decision.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class CompatibilityEngineTest {
    private final CompatibilityEngine engine = new CompatibilityEngine();
    private static final String BASE = """
            openapi: 3.0.3
            info: {title: Demo, version: '1'}
            paths:
              /me:
                get:
                  responses:
                    '200':
                      description: OK
                      content:
                        application/json:
                          schema:
                            type: object
                            properties: {id: {type: string}}
            """;

    private ComparisonReport compare(String candidate) {
        return engine.compare(BASE.getBytes(UTF_8), YAML, candidate.getBytes(UTF_8), YAML);
    }

    @Test void unchanged() {
        assertEquals(new ComparisonReport(PASS, java.util.List.of()), compare(BASE));
    }

    @Test void mixedFormats() throws Exception {
        var json = new ObjectMapper().writeValueAsBytes(
                new com.fasterxml.jackson.dataformat.yaml.YAMLMapper().readTree(BASE));
        assertEquals(PASS, engine.compare(json, JSON, BASE.getBytes(UTF_8), YAML).decision());
    }

    @Test void removed() {
        var result = compare(BASE.replace("id: {type: string}", ""));
        assertEquals(FAIL, result.decision());
        var finding = result.findings().getFirst();
        assertEquals("id", finding.field());
        assertEquals("/me", finding.path());
        assertEquals("GET", finding.method());
        assertEquals("200", finding.status());
    }

    @Test void additionsSortedAndRepeatable() {
        String next = BASE.replace("{id:", "{z: {type: string}, a: {type: integer}, id:");
        var result = compare(next);
        assertEquals(PASS, result.decision());
        assertEquals("a", result.findings().getFirst().field());
        assertEquals("z", result.findings().getLast().field());
        assertEquals(result, compare(next));
    }

    @Test void typeChangeBreaks() {
        assertEquals(FAIL, compare(BASE.replace("string", "integer")).decision());
    }

    @Test void missingReferenceIsInvalid() {
        assertThrows(IllegalArgumentException.class,
                () -> compare(BASE.replace("type: string", "$ref: '#/components/schemas/Id'")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"paths: [", "openapi: 3.1.0", "paths: {}", "x: !!java.lang.Object {}",
            "x: &a [*a]", "x: {$ref: 'https://example.invalid/a'}", "x: {$ref: '../x'}"})
    void rejected(String extra) {
        assertThrows(IllegalArgumentException.class, () -> compare(BASE + extra));
    }

    @Test void tooDeep() {
        assertThrows(IllegalArgumentException.class, () -> compare(BASE + "x: " + "[".repeat(45) + "]".repeat(45)));
    }

    @Test void ambiguousYamlKeys() {
        assertThrows(IllegalArgumentException.class,
                () -> compare(BASE.replace("id:", "true: {type: integer}, 'true':")));
    }

    @Test void unsupportedConstraintNeedsReview() {
        var report = compare(BASE.replace("type: string", "type: string, minLength: 2"));
        assertEquals(REVIEW_REQUIRED, report.decision());
        assertEquals(1, report.findings().size());
    }

    @Test void tooLarge() {
        assertThrows(IllegalArgumentException.class, () -> compare(BASE + " ".repeat(CompatibilityEngine.MAX_BYTES)));
    }

    @Test void invalidJson() {
        assertThrows(IllegalArgumentException.class,
                () -> engine.compare(BASE.getBytes(UTF_8), JSON, BASE.getBytes(UTF_8), YAML));
    }
}
