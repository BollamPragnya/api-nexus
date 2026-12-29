package com.apinexus.cli;

import com.apinexus.engine.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.file.*;
import java.util.Locale;
import static com.apinexus.engine.CompatibilityEngine.Format;

public final class Main {
    private static final String USAGE =
            "compare --baseline FILE --candidate FILE [--json]";

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        try {
            if (!(args.length == 5 || args.length == 6 && args[5].equals("--json"))
                    || !args[0].equals("compare") || !args[1].equals("--baseline")
                    || !args[3].equals("--candidate")) throw new IllegalArgumentException(USAGE);
            Format base = format(args[2]);
            Format next = format(args[4]);
            var report = new CompatibilityEngine().compare(read(args[2]), base, read(args[4]), next);
            ObjectMapper json = new ObjectMapper();
            if (args.length == 6) {
                out.println(json.writeValueAsString(report));
            } else {
                out.println(report.decision());
                for (var finding : report.findings()) {
                    out.printf("%s %s %s %s %s %s %s %s %s -> %s - %s%n", finding.severity(), finding.rule(),
                            finding.method(), json.writeValueAsString(finding.path()), finding.status(),
                            json.writeValueAsString(finding.mediaType()), finding.location(),
                            json.writeValueAsString(finding.field()), json.writeValueAsString(finding.before()),
                            json.writeValueAsString(finding.after()), finding.explanation());
                }
            }
            if (out.checkError()) throw new IOException();
            return report.decision() == ComparisonReport.Decision.PASS ? 0 : 2;
        } catch (InvalidPathException | IOException ex) {
            err.println("Cannot read local contract or write report");
        } catch (IllegalArgumentException ex) {
            err.println(ex.getMessage());
        }
        return 1;
    }

    private static byte[] read(String name) throws IOException {
        Path file = Path.of(name);
        if (!Files.isRegularFile(file)) throw new IOException();
        try (var stream = Files.newInputStream(file)) {
            return stream.readNBytes(CompatibilityEngine.MAX_BYTES + 1);
        }
    }

    private static Format format(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".json")) return Format.JSON;
        if (lower.endsWith(".yaml") || lower.endsWith(".yml")) return Format.YAML;
        throw new IllegalArgumentException("Expected .json, .yaml or .yml file");
    }
}
