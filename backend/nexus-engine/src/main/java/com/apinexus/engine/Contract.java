package com.apinexus.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.util.*;
import static com.apinexus.engine.SpecificationParser.require;

/** Per-document normalization. The parser never resolves a URL or file. */
final class Contract {
    static final Set<String> METHODS = Set.of("get", "post", "put", "delete", "patch", "options", "head", "trace");
    final JsonNode paths;
    final JsonNode schemes;
    final JsonNode security;
    private final JsonNode root;
    private int remaining = 50_000;
    private int characters = 4_194_304;
    boolean unsupported;
    boolean unsupportedSchema;

    Contract(JsonNode root) {
        this.root = root;
        paths = expand(root.get("paths"), new HashSet<>(), 0);
        security = root.path("security");
        schemes = expand(root.path("components").path("securitySchemes"), new HashSet<>(), 0);
        allow(root, "openapi info paths components security tags externalDocs");
        for (String path : names(paths)) {
            if (path.startsWith("x-")) {
                unsupported = true;
                continue;
            }
            require(path.startsWith("/"), "Invalid path");
            JsonNode item = paths.get(path);
            allow(item, "get post put delete patch options head trace parameters");
            for (String verb : verbs(item)) {
                JsonNode op = item.get(verb);
                require(op.isObject(), "Operation must be an object");
                allow(op, "operationId tags parameters requestBody responses security deprecated externalDocs");
                require(op.path("responses").isObject() && !op.get("responses").isEmpty(), "Missing responses");
                for (JsonNode parameter : parameters(item, op).values()) {
                    require(SpecificationParser.text(parameter.path("name"))
                            && Set.of("path", "query", "cookie", "header").contains(parameter.path("in").asText()),
                            "Parameter requires name and valid location");
                    if ("path".equals(parameter.path("in").asText())) {
                        require(parameter.path("required").asBoolean() &&
                                path.contains("{" + parameter.get("name").asText() + "}"), "Invalid path parameter");
                    }
                    allow(parameter, "name in required schema deprecated");
                    if (parameter.has("schema")) inspectSchema(parameter.get("schema"));
                    else unsupported = true;
                }
                if (op.has("requestBody")) {
                    require(op.path("requestBody").path("content").isObject(), "Request body requires content");
                    allow(op.get("requestBody"), "content required");
                    inspectContent(op.get("requestBody"));
                }
                for (String code : names(op.get("responses"))) {
                    if (code.startsWith("x-")) {
                        unsupported = true;
                        continue;
                    }
                    require(code.matches("[1-5]([0-9]{2}|XX)|default"), "Invalid response status");
                    JsonNode response = op.path("responses").get(code);
                    require(response.path("description").isTextual(), "Response requires a description");
                    allow(response, "content");
                    inspectContent(response);
                }
                authentication(op);
            }
        }
    }

    private JsonNode expand(JsonNode node, Set<String> stack, int depth) {
        require(--remaining >= 0 && depth <= 80, "Local expansion exceeds work or depth limit");
        if (node.has("$ref")) {
            String ref = node.get("$ref").asText();
            if (!stack.add(ref)) {
                unsupported = true;
                return JsonNodeFactory.instance.objectNode();
            }
            require(stack.size() <= 24, "Too many nested local references");
            if (node.size() > 1) unsupported = true;
            JsonNode value = expand(root.at(ref.substring(1)), stack, depth + 1);
            stack.remove(ref);
            return value;
        }
        if (node.isObject()) {
            ObjectNode out = JsonNodeFactory.instance.objectNode();
            for (String key : names(node)) {
                require((characters -= key.length()) >= 0, "Expanded contract too large");
                out.set(key, expand(node.get(key), stack, depth + 1));
            }
            return out;
        }
        if (node.isArray()) {
            ArrayNode out = JsonNodeFactory.instance.arrayNode();
            node.forEach(child -> out.add(expand(child, stack, depth + 1)));
            return out;
        }
        require((characters -= node.asText().length()) >= 0, "Expanded contract too large");
        return node;
    }

    private void allow(JsonNode node, String keys) {
        Set<String> allowed = Set.of((keys + " summary description example examples title").split(" "));
        if (!allowed.containsAll(names(node))) unsupported = true;
    }

    private void inspectContent(JsonNode body) {
        for (JsonNode media : body.path("content")) {
            allow(media, "schema");
            if (media.has("schema")) inspectSchema(media.get("schema"));
            else unsupported = true;
        }
    }

    static Set<String> unsupportedKeys(JsonNode schema) {
        var keys = names(schema);
        keys.removeAll(Set.of("type", "properties", "items", "required", "deprecated",
                "title", "description", "example"));
        return keys;
    }

    private void inspectSchema(JsonNode schema) {
        require(schema.isObject(), "Schema must be an object");
        unsupportedSchema |= !unsupportedKeys(schema).isEmpty();
        String type = type(schema);
        if (type.isEmpty()) unsupportedSchema = true;
        else require(Set.of("array", "object", "string", "integer", "number", "boolean").contains(type),
                "Invalid OpenAPI schema type");
        if (type.equals("array")) require(schema.path("items").isObject(), "Array schema requires items");
        if (schema.has("properties")) require(schema.path("properties").isObject(), "Properties must be an object");
        if (schema.has("required")) require(schema.path("required").isArray()
                && !schema.get("required").isEmpty(), "Schema required must be a nonempty list");
        if (schema.has("items")) inspectSchema(schema.get("items"));
        for (JsonNode child : schema.path("properties")) inspectSchema(child);
        Set<String> required = new HashSet<>();
        for (JsonNode name : schema.path("required")) {
            require(name.isTextual() && required.add(name.asText()), "Invalid or duplicate required property");
            if (!schema.path("properties").has(name.asText())) unsupported = true;
        }
    }

    static String type(JsonNode schema) {
        return schema.path("type").asText(schema.has("properties") ? "object" : "");
    }

    static SortedSet<String> names(JsonNode node) {
        SortedSet<String> keys = new TreeSet<>();
        node.fieldNames().forEachRemaining(keys::add);
        return keys;
    }

    static SortedSet<String> verbs(JsonNode item) {
        var verbs = names(item);
        verbs.retainAll(METHODS);
        return verbs;
    }

    record Parameter(String in, String name) {}

    static Map<Parameter, JsonNode> parameters(JsonNode item, JsonNode op) {
        Map<Parameter, JsonNode> result = new LinkedHashMap<>();
        for (JsonNode owner : List.of(item, op)) {
            Set<Parameter> seen = new HashSet<>();
            for (JsonNode p : owner.path("parameters")) {
                String in = p.path("in").asText();
                String name = p.path("name").asText();
                var key = new Parameter(in, in.equals("header") ? name.toLowerCase(Locale.ROOT) : name);
                require(seen.add(key), "Duplicate parameter");
                result.put(key, p);
            }
        }
        return result;
    }

    // Each conjunction is a sorted map. Empty requirements permit anonymous access.
    Set<String> authentication(JsonNode operation) {
        JsonNode requirements = operation.has("security") ? operation.get("security") : security;
        Set<String> alternatives = new TreeSet<>();
        for (JsonNode requirement : requirements) {
            ObjectNode normalized = JsonNodeFactory.instance.objectNode();
            for (String scheme : names(requirement)) {
                require(schemes.has(scheme), "Undefined security scheme");
                Set<String> scopes = new TreeSet<>();
                requirement.get(scheme).forEach(scope -> scopes.add(scope.asText()));
                scopes.forEach(normalized.putArray(scheme)::add);
            }
            alternatives.add(normalized.toString());
        }
        if (alternatives.isEmpty()) alternatives.add("{}");
        return alternatives;
    }
}
