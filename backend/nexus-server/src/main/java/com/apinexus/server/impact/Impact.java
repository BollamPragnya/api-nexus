package com.apinexus.server.impact;

import com.apinexus.engine.ComparisonReport;
import com.apinexus.engine.ComparisonReport.Finding;
import java.util.*;

public record Impact(ComparisonReport comparison, List<Match> matches, List<String> unknown) {
    public record Dependency(UUID id, UUID consumerId, String name, String owner, String kind,
                             String path, String method, String location, String field, String status) {}
    public record Match(String findingId, UUID consumerId, String consumer, String owner, String confidence,
                        String severity, String advice) {}

    static Impact analyze(ComparisonReport report, List<Dependency> dependencies) {
        List<Match> matches=new ArrayList<>();
        List<String> unknown=new ArrayList<>();
        for (Finding finding : report.findings()) {
            Map<UUID,Match> unique=new LinkedHashMap<>();
            for (Dependency dependency : dependencies) {
                String match=confidence(finding,dependency);
                if (match==null) continue;
                if (match.equals("EXACT") || !unique.containsKey(dependency.consumerId)) {
                    unique.put(dependency.consumerId, new Match(finding.id(),dependency.consumerId,dependency.name,
                            dependency.owner,match,finding.severity().name(),advice(finding,match)));
                }
            }
            if (unique.isEmpty()) unknown.add(finding.id());
            matches.addAll(unique.values());
        }
        return new Impact(report,List.copyOf(matches),List.copyOf(unknown));
    }

    private static String confidence(Finding f,Dependency d) {
        if (d.kind.equals("API") || f.path().isEmpty()) return "POSSIBLE";
        if (!d.path.equals(f.path())) return null;
        if (d.kind.equals("ENDPOINT") || f.method().isEmpty()) return "POSSIBLE";
        if (!d.method.equals(f.method())) return null;
        boolean operation=f.rule().equals("operation.removed") || f.rule().equals("method.changed");
        if (d.kind.equals("METHOD")) return operation ? "EXACT" : "POSSIBLE";
        if (operation) return "EXACT";
        if (d.kind.equals("PARAMETER")) {
            if (!f.rule().startsWith("parameter.")) return f.location().isEmpty() ? "POSSIBLE" : null;
            return d.location.equals(f.location()) && d.field.equals(f.field()) ? "EXACT" : null;
        }
        if (!f.location().equals("response")) return f.location().isEmpty() ? "POSSIBLE" : null;
        if (!d.status.equals(f.status())) return null;
        if (f.field().isEmpty()) return "POSSIBLE";
        if (f.field().equals(d.field)) return "EXACT";
        return d.field.startsWith(f.field()+"/") || d.field.startsWith(f.field()+"[]") ? "POSSIBLE" : null;
    }

    private static String advice(Finding f,String confidence) {
        if (confidence.equals("POSSIBLE")) return "Verify use of this operation with the consumer owner.";
        if (f.rule().equals("response.property.removed")) return "Migrate reads of "+f.field()+" before release.";
        if (f.rule().startsWith("parameter.")) return "Update request construction and test the parameter.";
        if (f.rule().startsWith("response.")) return "Check deserialization against the candidate response.";
        return "Update the client operation and run its integration tests.";
    }
}
