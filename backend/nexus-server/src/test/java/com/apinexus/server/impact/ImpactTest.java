package com.apinexus.server.impact;

import com.apinexus.engine.ComparisonReport;
import com.apinexus.engine.ComparisonReport.*;
import com.apinexus.server.impact.Impact.Dependency;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ImpactTest {
    private final UUID consumer = UUID.randomUUID();
    private final Finding query = new Finding("1", Severity.BREAKING, "parameter.removed",
            "/orders", "GET", "", "", "query", "sort", "sort", "", "Removed");
    private final ComparisonReport report = new ComparisonReport(Decision.FAIL, List.of(query));

    private Dependency dependency(String kind,String path,String method,String location,String field) {
        return new Dependency(UUID.randomUUID(),consumer,"Catalog","Sales",kind,path,method,location,field,"");
    }

    @Test void parameterCoordinatesAndDeduplication() {
        var broad = dependency("API","","","","");
        var method = dependency("METHOD","/orders","GET","","");
        var exact = dependency("PARAMETER","/orders","GET","query","sort");
        assertEquals("POSSIBLE",Impact.analyze(report,List.of(method)).matches().getFirst().confidence());
        var result = Impact.analyze(report,List.of(broad,exact,method));
        assertEquals(1,result.matches().size());
        assertEquals("EXACT",result.matches().getFirst().confidence());
        assertTrue(result.unknown().isEmpty());
    }

    @Test void unrelatedCoordinatesAreNotReported() {
        var result=Impact.analyze(report,List.of(
                dependency("PARAMETER","/orders","GET","header","sort"),
                dependency("ENDPOINT","/products","","",""),
                dependency("METHOD","/orders","POST","",""),
                dependency("PARAMETER","/orders","GET","query","limit")));
        assertEquals(List.of("1"),result.unknown());
        assertTrue(result.matches().isEmpty());
    }
}
