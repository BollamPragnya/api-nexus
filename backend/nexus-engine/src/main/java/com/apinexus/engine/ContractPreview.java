package com.apinexus.engine;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import static com.apinexus.engine.Contract.*;

/** A bounded, offline preview. Reuses the same validation and local references as comparison. */
public record ContractPreview(String title, String version, List<Operation> operations,
                              JsonNode schemas, JsonNode securitySchemes, boolean reviewRequired) {
    public record Operation(String path, String method, boolean deprecated, List<JsonNode> parameters,
                            JsonNode requestBody, JsonNode responses, JsonNode authentication) {}

    public static ContractPreview inspect(byte[] bytes, CompatibilityEngine.Format format) {
        JsonNode root = SpecificationParser.parse(bytes, format);
        Contract c = new Contract(root);
        var operations = new ArrayList<Operation>();
        for (String path : names(c.paths)) {
            var item = c.paths.get(path);
            for (String method : verbs(item)) {
                var op = item.get(method);
                operations.add(new Operation(path, method.toUpperCase(Locale.ROOT), op.path("deprecated").asBoolean(),
                        List.copyOf(parameters(item, op).values()), op.get("requestBody"), op.get("responses"),
                        op.has("security") ? op.get("security") : c.security));
            }
        }
        return new ContractPreview(root.at("/info/title").asText(), root.at("/info/version").asText(),
                List.copyOf(operations), root.at("/components/schemas"), c.schemes, c.unsupported || c.unsupportedSchema);
    }
}
