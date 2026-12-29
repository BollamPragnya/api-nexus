package com.apinexus.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import static com.apinexus.engine.CompatibilityEngine.Format.YAML;
import static com.apinexus.engine.ComparisonReport.*;
import static com.apinexus.engine.ComparisonReport.Severity.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class RuleMatrixTest {
    private static final String HEAD = "openapi: 3.0.3\ninfo: {title: Demo, version: '1'}\n";
    private static final String STRING = "{type: string}";
    private static final String OBJECT = "{type: object, properties: {id: {type: string}}}";
    private static final String REQUIRED = OBJECT.replace("object,", "object, required: [id],");
    private static final String EMPTY = "{type: object, properties: {}}";
    private static final String PARAM = "{in: query, name: q, schema: {type: string}}";
    private static final String MUST = PARAM.replace("in:", "required: true, in:");
    private static final String AUTH = "components: {securitySchemes: {token: {type: http, scheme: bearer}, "
            + "key: {type: apiKey, name: X-Key, in: header}}}\n";

    private static String doc(String extra, String schema) {
        return HEAD + "paths: {/me: {get: {" + extra + "responses: {'200': {description: OK, content: "
                + content(schema) + "}}}}}\n";
    }

    private static String content(String schema) {
        return "{application/json: {schema: " + schema + "}}";
    }

    private static String request(String schema, boolean required) {
        return doc("requestBody: {required: " + required + ", content: " + content(schema) + "}, ", STRING)
                .replace("get:", "post:");
    }

    private static String param(String value) {
        return doc("parameters: [" + value + "], ", STRING);
    }

    private static ComparisonReport diff(String a, String b) {
        return new CompatibilityEngine().compare(a.getBytes(UTF_8), YAML, b.getBytes(UTF_8), YAML);
    }

    static Stream<Arguments> matrix() {
        String base = doc("", STRING);
        String none = HEAD + "paths: {}\n";
        String post = base.replace("get:", "post:");
        String both = base.replace("get:", "post: {responses: {'204': {description: OK}}}, get:");
        String more = base.replace("'200':", "'403': {description: Forbidden}, '200':");
        String responseMedia = base.replace("application/json:", "text/plain: {schema: {type: string}}, application/json:");
        String body = request(STRING, false);
        String requestMedia = body.replaceFirst("application/json:", "text/plain: {schema: {type: string}}, application/json:");
        String deprecated = doc("deprecated: true, ", STRING);
        String secure = base + AUTH + "security: [{token: []}]\n";
        String open = base + AUTH;
        String either = secure.replace("[{token: []}]", "[{token: []}, {key: []}]");
        return Stream.of(
                arguments(none, base, "endpoint.added", COMPATIBLE),
                arguments(base, none, "operation.removed", BREAKING),
                arguments(base, both, "operation.added", COMPATIBLE),
                arguments(both, base, "operation.removed", BREAKING),
                arguments(base, post, "method.changed", BREAKING),
                arguments(base, param(PARAM), "parameter.added", COMPATIBLE),
                arguments(base, param(MUST), "parameter.added", BREAKING),
                arguments(param(PARAM), base, "parameter.removed", BREAKING),
                arguments(param(PARAM), param(MUST), "parameter.required", BREAKING),
                arguments(param(MUST), param(PARAM), "parameter.required", COMPATIBLE),
                arguments(param(PARAM), param(PARAM.replace("string", "number")), "parameter.type", BREAKING),
                arguments(post, body, "request.body", COMPATIBLE),
                arguments(post, request(STRING, true), "request.body", BREAKING),
                arguments(body, post, "request.body", BREAKING),
                arguments(body, request(STRING, true), "request.required", BREAKING),
                arguments(request(STRING, true), body, "request.required", COMPATIBLE),
                arguments(body, request(OBJECT, false), "request.type", BREAKING),
                arguments(request(EMPTY, false), request(REQUIRED, false), "request.property.added", BREAKING),
                arguments(request(EMPTY, false), request(OBJECT, false), "request.property.added", COMPATIBLE),
                arguments(request(OBJECT, false), request(EMPTY, false), "request.property.removed", BREAKING),
                arguments(request(OBJECT, false), request(REQUIRED, false), "request.property.required", BREAKING),
                arguments(request(REQUIRED, false), request(OBJECT, false), "request.property.required", COMPATIBLE),
                arguments(doc("", EMPTY), doc("", REQUIRED), "response.property.added", COMPATIBLE),
                arguments(doc("", REQUIRED), doc("", EMPTY), "response.property.removed", BREAKING),
                arguments(doc("", OBJECT), doc("", REQUIRED), "response.property.required", COMPATIBLE),
                arguments(doc("", REQUIRED), doc("", OBJECT), "response.property.required", BREAKING),
                arguments(doc("", OBJECT), doc("", OBJECT.replace("string", "boolean")), "response.type", BREAKING),
                arguments(body, requestMedia, "request.media", COMPATIBLE),
                arguments(requestMedia, body, "request.media", BREAKING),
                arguments(base, responseMedia, "response.media", COMPATIBLE),
                arguments(responseMedia, base, "response.media", BREAKING),
                arguments(base, more, "response.status", WARNING),
                arguments(more, base, "response.status", BREAKING),
                arguments(open, secure, "authentication", BREAKING),
                arguments(secure, open, "authentication", WARNING),
                arguments(secure, either, "authentication", WARNING),
                arguments(either, secure, "authentication", BREAKING),
                arguments(secure, secure.replace("bearer", "basic"), "authentication.scheme", REVIEW_REQUIRED),
                arguments(base, deprecated, "deprecation", WARNING),
                arguments(deprecated, base, "deprecation", INFORMATIONAL),
                arguments(base, doc("", "{oneOf: [{type: string}, {type: number}]}"), "unsupported", REVIEW_REQUIRED));
    }

    @ParameterizedTest(name = "{index} {2} {3}")
    @MethodSource("matrix")
    void matrixDecision(String a, String b, String rule, Severity severity) {
        ComparisonReport report = diff(a, b);
        assertEquals(1, report.findings().size(), report.toString());
        Finding finding = report.findings().getFirst();
        assertEquals(rule, finding.rule());
        assertEquals(severity, finding.severity());
        assertEquals(switch (severity) {
            case BREAKING -> Decision.FAIL;
            case REVIEW_REQUIRED -> Decision.REVIEW_REQUIRED;
            default -> Decision.PASS;
        }, report.decision());
        assertTrue(diff(a, a).findings().isEmpty());
    }

    @Test void inheritedParametersAndHeaderCase() {
        String header = PARAM.replace("query", "header").replace("q,", "X-Token,");
        String operation = param(header);
        String shared = doc("", STRING).replace("get:", "parameters: [" + header + "], get:");
        assertTrue(diff(shared, operation.replace("X-Token", "x-token")).findings().isEmpty());
        String override = shared.replace("get: {", "get: {parameters: [" + header.replace("string", "number") + "], ");
        assertEquals(Decision.FAIL, diff(shared, override).decision());
    }

    @Test void securityOrderingAndOverrides() {
        String a = doc("", STRING) + AUTH + "security: [{token: []}, {key: []}]\n";
        assertTrue(diff(a, a.replace("{token: []}, {key: []}", "{key: []}, {token: []}")).findings().isEmpty());
        assertEquals(WARNING, diff(a, a.replace("get: {", "get: {security: [], ")).findings().getFirst().severity());
    }

    @Test void referenceArrayAndRepeatability() throws Exception {
        String a = doc("", "{type: array, items: {$ref: '#/components/schemas/User'}}")
                + "components: {schemas: {User: " + OBJECT + "}}\n";
        String b = a.replace(OBJECT, EMPTY);
        assertTrue(diff(a, doc("", "{type: array, items: " + OBJECT + "}")).findings().isEmpty());
        var finding = diff(a, b).findings().getFirst();
        assertEquals("[]/id", finding.field());
        assertEquals("application/json", finding.mediaType());
        assertEquals("string", finding.before());
        assertEquals("GET", finding.method());
        ObjectMapper mapper = new ObjectMapper();
        assertEquals(mapper.writeValueAsString(diff(a, b)), mapper.writeValueAsString(diff(a, b)));
    }

    @Test void cycleNeedsReview() {
        String ref = "{$ref: '#/components/schemas/User'}";
        String cyclic = doc("", ref) + "components: {schemas: {User: " + OBJECT.replace(STRING, ref) + "}}\n";
        assertEquals(Decision.REVIEW_REQUIRED, diff(cyclic, cyclic).decision());
    }

    @Test void mapOrderCannotChangeIdsOrSerializedReport() throws Exception {
        String a = doc("", EMPTY);
        String b = doc("", OBJECT.replace("id:", "age: {type: integer}, id:"));
        String reordered = doc("", OBJECT.replace("id: {type: string}", "id: {type: string}, age: {type: integer}"));
        var mapper = new ObjectMapper();
        assertArrayEquals(mapper.writeValueAsBytes(diff(a, b)), mapper.writeValueAsBytes(diff(a, reordered)));
        assertEquals(2, diff(a, b).findings().stream().map(Finding::id).distinct().count());
    }

    @Test void boundedReferenceChain() {
        StringBuilder chain = new StringBuilder(doc("", "{$ref: '#/components/schemas/T0'}"))
                .append("components:\n  schemas:\n");
        for (int i = 0; i < 25; i++) {
            chain.append("    T").append(i).append(": {$ref: '#/components/schemas/T").append(i + 1).append("'}\n");
        }
        chain.append("    T25: {type: string}\n");
        var failure = assertThrows(IllegalArgumentException.class, () -> diff(doc("", STRING), chain.toString()));
        assertTrue(failure.getMessage().contains("nested local references"), failure.getMessage());
    }

    @Test void scopedAuthReplacementNeedsReview() {
        String a = doc("", STRING) + AUTH + "security: [{token: []}]\n";
        assertEquals(Decision.REVIEW_REQUIRED, diff(a, a.replace("{token: []}", "{key: []}")).decision());
    }

    @Test void invalidOpenApiAndUnsafeReferences() {
        String base = doc("", STRING);
        for (String bad : List.of(base.replace("description: OK, ", ""), doc("", "{type: bogus}"),
                doc("", "{$ref: 'file:///tmp/demo'}"), doc("", "{$ref: '#/components/schemas/Missing'}"),
                base.replace("responses:", "responses: {}, extra:"))) {
            assertThrows(IllegalArgumentException.class, () -> diff(base, bad), bad);
        }
    }

    @Test void breakOutranksReview() {
        assertEquals(Decision.FAIL, diff(doc("", OBJECT), doc("", EMPTY.replace("object,", "object, nullable: true,"))).decision());
    }
}
