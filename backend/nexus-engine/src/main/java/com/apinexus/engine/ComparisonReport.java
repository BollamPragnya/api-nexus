package com.apinexus.engine;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

public record ComparisonReport(Decision decision, List<Finding> findings, String ruleSetVersion) {
    public static final String VERSION = "1.0";
    public enum Decision { PASS, FAIL, REVIEW_REQUIRED }
    public enum Severity { BREAKING, COMPATIBLE, REVIEW_REQUIRED, WARNING, INFORMATIONAL }

    public record Finding(String id, Severity severity, String rule, String path, String method,
                          String status, String mediaType, String location, String field,
                          String before, String after, String explanation) {
        static String identifier(String... parts) {
            StringBuilder key = new StringBuilder(VERSION);
            for (String part : parts) key.append('|').append(part.length()).append(':').append(part);
            return UUID.nameUUIDFromBytes(key.toString().getBytes(StandardCharsets.UTF_8)).toString();
        }
    }

    public ComparisonReport(Decision decision, List<Finding> findings) {
        this(decision, findings, VERSION);
    }

    public ComparisonReport {
        findings = List.copyOf(findings);
    }
}
