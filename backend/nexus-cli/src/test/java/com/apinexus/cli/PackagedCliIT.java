package com.apinexus.cli;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.*;

class PackagedCliIT {
    @ParameterizedTest
    @CsvSource({
            "demo-baseline,users/v1-compatible.yaml,0,PASS,COMPATIBLE,nickname",
            "demo-baseline,users/v2-breaking.yaml,2,FAIL,BREAKING,email",
            "demo-baseline,users/v1-deprecated.yaml,0,PASS,WARNING,''",
            "v1-deprecated,users/demo-baseline.yaml,0,PASS,INFORMATIONAL,''",
            "demo-baseline,users/v1-review.yaml,2,REVIEW_REQUIRED,REVIEW_REQUIRED,email",
            "demo-baseline,invalid/malformed.yaml,1,Malformed,unused,unused",
            "demo-baseline,invalid/malformed.json,1,Malformed,unused,unused"})
    void execute(String base, String file, int code, String expected, String severity,
                 String field, @TempDir Path temp) throws Exception {
        String fixtures = "../../mock-specifications/";
        Path output = temp.resolve("output");
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", "target/nexus-cli.jar", "compare", "--baseline", fixtures + "users/" + base + ".yaml",
                "--candidate", fixtures + file, "--json").redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertTrue(process.waitFor(20, TimeUnit.SECONDS));
            String report = Files.readString(output);
            assertEquals(code, process.exitValue(), report);
            if (code == 1) {
                assertTrue(report.contains(expected));
            } else {
                var result = new ObjectMapper().readTree(report);
                assertEquals(expected, result.path("decision").asText());
                assertEquals("1.0", result.path("ruleSetVersion").asText());
                assertEquals(severity, result.at("/findings/0/severity").asText());
                assertFalse(result.at("/findings/0/id").asText().isBlank());
                assertEquals(field, result.at("/findings/0/field").asText());
            }
        } finally {
            process.destroyForcibly();
        }
    }
}
