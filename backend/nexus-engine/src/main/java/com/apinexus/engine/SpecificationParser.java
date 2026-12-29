package com.apinexus.engine;

import com.fasterxml.jackson.core.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.dataformat.yaml.*;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import io.swagger.v3.parser.core.models.SwaggerParseResult;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

final class SpecificationParser {
    static final int LIMIT = 1_048_576;
    private static final int DEPTH = 40;
    private static final ObjectMapper JSON = new ObjectMapper(JsonFactory.builder()
            .streamReadConstraints(StreamReadConstraints.builder().maxNestingDepth(DEPTH).build())
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    static JsonNode parse(byte[] bytes, CompatibilityEngine.Format format) {
        if (bytes.length > LIMIT) throw new IllegalArgumentException("Contract exceeds 1 MiB");
        JsonNode root;
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            root = switch (format) {
                case JSON -> JSON.readTree(text);
                case YAML -> yaml(text);
            };
        } catch (IOException | RuntimeException ex) {
            throw new IllegalArgumentException("Malformed or unsafe " + format + " contract");
        }
        require(root.path("openapi").asText().matches("3\\.0\\.\\d+"), "Expected OpenAPI 3.0.x");
        require(text(root.path("info").path("title")) && text(root.path("info").path("version")),
                "Expected info.title and info.version strings");
        require(root.path("paths").isObject(), "Expected paths object");
        checkReferences(root, root);
        ParseOptions options = new ParseOptions();
        options.setResolve(false);
        options.setResolveFully(false);
        options.setValidateExternalRefs(false);
        options.setValidateInternalRefs(false);
        options.setFlatten(false);
        // Preserve original field presence for comparisons. Swagger may infer defaults.
        SwaggerParseResult result;
        try {
            result = new OpenAPIV3Parser().parseJsonNode(null, root.deepCopy(), options);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("Invalid OpenAPI structure");
        }
        if (result.getMessages() != null && !result.getMessages().isEmpty()) {
            String detail = result.getMessages().getFirst().replaceAll("\\p{Cntrl}", " ");
            throw new IllegalArgumentException("Invalid OpenAPI: " + detail.substring(0, Math.min(240, detail.length())));
        }
        require(result.getOpenAPI() != null, "Invalid OpenAPI document");
        return root;
    }

    private static final YAMLMapper YAML = YAMLMapper.builder(YAMLFactory.builder()
            .streamReadConstraints(StreamReadConstraints.builder().maxNestingDepth(DEPTH).build())
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();

    // Reject unsafe YAML events before constructing the bounded Swagger input tree.
    private static JsonNode yaml(String text) throws IOException {
        try (YAMLParser parser = YAML.getFactory().createParser(text)) {
            while (parser.nextToken() != null) {
                if (parser.isCurrentAlias() || parser.getTypeId() != null
                        || parser.currentToken() == JsonToken.FIELD_NAME && "<<".equals(parser.currentName())) {
                    throw new IllegalArgumentException();
                }
            }
        }
        return YAML.readTree(text);
    }

    private static void checkReferences(JsonNode node, JsonNode root) {
        if (node.has("$ref")) {
            String ref = node.path("$ref").asText();
            require(ref.startsWith("#/"), "External references are disabled");
            require(ref.length() <= 1024 && ref.chars().filter(c -> c == '/').count() <= DEPTH
                    && root.at(ref.substring(1)).isObject(), "Invalid local reference");
        }
        node.forEach(child -> checkReferences(child, root));
    }

    static boolean text(JsonNode node) {
        return node.isTextual() && !node.textValue().isBlank();
    }

    static void require(boolean valid, String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }
}
