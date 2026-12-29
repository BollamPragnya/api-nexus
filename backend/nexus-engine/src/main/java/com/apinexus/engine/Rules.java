package com.apinexus.engine;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import static com.apinexus.engine.Contract.*;
import static com.apinexus.engine.ComparisonReport.*;
import static com.apinexus.engine.ComparisonReport.Severity.*;

final class Rules {
    private final Contract base;
    private final Contract next;
    private final List<Finding> findings = new ArrayList<>();

    Rules(Contract base, Contract next) {
        this.base = base;
        this.next = next;
    }

    private record At(String path, String verb, String status, String media, String location, String field) {
        At(String path, String verb) {
            this(path, verb.toUpperCase(Locale.ROOT), "", "", "", "");
        }
        At target(String status, String media, String location, String field) {
            return new At(path, verb, status, media, location, field);
        }
        At child(String key) {
            String escaped = key.replace("~", "~0").replace("/", "~1").replace("[", "~2");
            return target(status, media, location, field.isEmpty() ? escaped : field + "/" + escaped);
        }
    }

    private void emit(At at, Severity severity, String rule, String old, String value, String why) {
        String id = Finding.identifier(rule, at.path, at.verb, at.status, at.media, at.location, at.field, old, value);
        findings.add(new Finding(id, severity, rule, at.path, at.verb, at.status,
                at.media, at.location, at.field, old, value, why));
    }

    ComparisonReport evaluate() {
        var global = new At("", "");
        if (!base.schemes.equals(next.schemes)) {
            emit(global, REVIEW_REQUIRED, "authentication.scheme", names(base.schemes).toString(),
                    names(next.schemes).toString(), "Review security scheme definitions");
        }
        for (String path : union(base.paths, next.paths)) {
            if (path.startsWith("x-")) continue;
            JsonNode a = base.paths.path(path), b = next.paths.path(path);
            if (a.isMissingNode()) {
                emit(new At(path, ""), COMPATIBLE, "endpoint.added", "", path, "New endpoint");
                continue;
            }
            var removed = verbs(a);
            removed.removeAll(verbs(b));
            var added = verbs(b);
            added.removeAll(verbs(a));
            if (removed.size() == 1 && added.size() == 1) {
                emit(new At(path, removed.first()), BREAKING, "method.changed", removed.first().toUpperCase(Locale.ROOT),
                        added.first().toUpperCase(Locale.ROOT), "Callers must change HTTP method");
            } else {
                for (String verb : removed) emit(new At(path, verb), BREAKING, "operation.removed",
                        verb, "", "Existing HTTP operation removed");
                for (String verb : added) emit(new At(path, verb), COMPATIBLE, "operation.added",
                        "", verb, "Additional HTTP operation");
            }
            for (String verb : verbs(a)) {
                if (!b.has(verb)) continue;
                At at = new At(path, verb);
                JsonNode old = a.get(verb), value = b.get(verb);
                deprecated(at, old, value);
                authentication(at, base.authentication(old), next.authentication(value));
                compareParameters(at, parameters(a, old), parameters(b, value));
                body(at, old.path("requestBody"), value.path("requestBody"));
                responses(at, old.get("responses"), value.get("responses"));
            }
        }
        boolean unlocatedSchema = (base.unsupportedSchema || next.unsupportedSchema)
                && findings.stream().noneMatch(f -> f.rule().equals("unsupported"));
        if (base.unsupported || next.unsupported || unlocatedSchema) {
            emit(global, REVIEW_REQUIRED, "unsupported", "", "", "Contract uses features outside the supported rules");
        }
        findings.sort(Comparator.comparing(Finding::path).thenComparing(Finding::method)
                .thenComparing(Finding::status).thenComparing(Finding::mediaType)
                .thenComparing(Finding::location).thenComparing(Finding::field)
                .thenComparing(Finding::rule).thenComparing(Finding::id));
        Decision decision = findings.stream().anyMatch(f -> f.severity() == BREAKING) ? Decision.FAIL
                : findings.stream().anyMatch(f -> f.severity() == REVIEW_REQUIRED)
                ? Decision.REVIEW_REQUIRED : Decision.PASS;
        return new ComparisonReport(decision, findings);
    }

    private static Set<String> union(JsonNode a, JsonNode b) {
        var keys = names(a);
        keys.addAll(names(b));
        return keys;
    }

    private void deprecated(At at, JsonNode a, JsonNode b) {
        boolean old = a.path("deprecated").asBoolean(), value = b.path("deprecated").asBoolean();
        if (old != value) emit(at, value ? WARNING : INFORMATIONAL, "deprecation",
                String.valueOf(old), String.valueOf(value), value ? "Plan migration" : "Deprecation withdrawn");
    }

    private void authentication(At at, Set<String> a, Set<String> b) {
        if (a.equals(b)) return;
        Severity severity;
        if (b.contains("{}") || b.containsAll(a)) severity = WARNING;
        else if (a.contains("{}") || a.containsAll(b)) severity = BREAKING;
        else severity = REVIEW_REQUIRED;
        emit(at, severity, "authentication", a.toString(), b.toString(),
                "Effective authentication alternatives changed");
    }

    private void compareParameters(At at, Map<Parameter, JsonNode> a, Map<Parameter, JsonNode> b) {
        var keys = new LinkedHashSet<>(a.keySet());
        keys.addAll(b.keySet());
        for (Parameter key : keys) {
            At param = at.target("", "", key.in(), key.name());
            JsonNode old = a.get(key), value = b.get(key);
            if (value == null) {
                emit(param, BREAKING, "parameter.removed", key.name(), "", "Declared input removed");
            } else if (old == null) {
                boolean required = value.path("required").asBoolean();
                emit(param, required ? BREAKING : COMPATIBLE, "parameter.added", "",
                        required ? "required" : "optional", "New operation parameter");
            } else {
                required(param, "parameter.required", old.path("required").asBoolean(),
                        value.path("required").asBoolean(), false);
                deprecated(param, old, value);
                schema(param, "parameter", old.path("schema"), value.path("schema"));
            }
        }
    }

    private void required(At at, String rule, boolean old, boolean value, boolean response) {
        if (old == value) return;
        emit(at, value == response ? COMPATIBLE : BREAKING, rule, String.valueOf(old),
                String.valueOf(value), response ? "Response guarantee changed" : "Input obligation changed");
    }

    private void body(At at, JsonNode a, JsonNode b) {
        At body = at.target("", "", "request", "");
        boolean required = b.path("required").asBoolean();
        if (a.isMissingNode() != b.isMissingNode()) {
            emit(body, b.isMissingNode() || required ? BREAKING : COMPATIBLE, "request.body",
                    presence(a), presence(b), "Request body availability changed");
        } else if (!a.isMissingNode()) {
            required(body, "request.required", a.path("required").asBoolean(), required, false);
            media(body, "request", a.path("content"), b.path("content"));
        }
    }

    private static String presence(JsonNode node) {
        return node.isMissingNode() ? "absent" : node.path("required").asBoolean() ? "required" : "optional";
    }

    private void responses(At at, JsonNode a, JsonNode b) {
        for (String status : union(a, b)) {
            At response = at.target(status, "", "response", "");
            if (!a.has(status) || !b.has(status)) {
                emit(response, b.has(status) ? WARNING : BREAKING, "response.status",
                        a.has(status) ? status : "", b.has(status) ? status : "", "Documented response status changed");
            } else media(response, "response", a.get(status).path("content"), b.get(status).path("content"));
        }
    }

    private void media(At at, String side, JsonNode a, JsonNode b) {
        for (String name : union(a, b)) {
            At content = at.target(at.status, name, side, "");
            if (!a.has(name) || !b.has(name)) {
                emit(content, b.has(name) ? COMPATIBLE : BREAKING, side + ".media",
                        a.has(name) ? name : "", b.has(name) ? name : "", "Supported media type changed");
            } else schema(content, side, a.get(name).path("schema"), b.get(name).path("schema"));
        }
    }

    private static Set<String> mandatory(JsonNode schema) {
        Set<String> names = new HashSet<>();
        schema.path("required").forEach(name -> names.add(name.asText()));
        return names;
    }

    private void schema(At at, String side, JsonNode a, JsonNode b) {
        String old = type(a), value = type(b);
        Set<String> previous = unsupportedKeys(a), current = unsupportedKeys(b);
        if (!previous.isEmpty() || !current.isEmpty()) {
            emit(at, REVIEW_REQUIRED, "unsupported", previous.toString(), current.toString(),
                    "Review schema keywords outside the supported rules");
        }
        if (old.isEmpty() || value.isEmpty()) return;
        if (!old.equals(value)) {
            emit(at, BREAKING, side + ".type", old, value, "Wire type changed");
            return;
        }
        deprecated(at, a, b);
        if (old.equals("array")) {
            schema(at.target(at.status, at.media, at.location, at.field + "[]"), side, a.get("items"), b.get("items"));
        }
        JsonNode left = a.path("properties"), right = b.path("properties");
        Set<String> was = mandatory(a), now = mandatory(b);
        boolean response = side.equals("response");
        for (String key : union(left, right)) {
            At property = at.child(key);
            if (!left.has(key)) {
                emit(property, !response && now.contains(key) ? BREAKING : COMPATIBLE, side + ".property.added",
                        "", type(right.get(key)), now.contains(key) ? "Required field added" : "Optional field added");
            } else if (!right.has(key)) {
                emit(property, BREAKING, side + ".property.removed", type(left.get(key)), "", "Declared field removed");
            } else {
                required(property, side + ".property.required", was.contains(key), now.contains(key), response);
                schema(property, side, left.get(key), right.get(key));
            }
        }
    }
}
