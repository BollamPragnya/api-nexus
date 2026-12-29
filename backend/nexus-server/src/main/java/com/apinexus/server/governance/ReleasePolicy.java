package com.apinexus.server.governance;

import com.apinexus.engine.ComparisonReport;
import static com.apinexus.engine.ComparisonReport.Severity.*;

final class ReleasePolicy {
    record Verdict(String decision, String reason) {}

    static Verdict evaluate(ComparisonReport report, boolean exception, boolean plan) {
        boolean breaking=false, review=false, deprecated=false;
        for (var finding:report.findings()) {
            breaking |= finding.severity()==BREAKING;
            review |= finding.severity()==REVIEW_REQUIRED;
            deprecated |= finding.rule().equals("deprecation") && finding.severity()==WARNING;
        }
        if (breaking && !exception) return new Verdict("FAIL","Breaking changes require an approved exception");
        if (review) return new Verdict("REVIEW_REQUIRED","Resolve unsupported or ambiguous changes");
        if (deprecated && !plan) return new Verdict("REVIEW_REQUIRED","Record a deprecation migration plan");
        return new Verdict("PASS",breaking?"Covered by a time-limited exception":"Policy checks passed");
    }
}
