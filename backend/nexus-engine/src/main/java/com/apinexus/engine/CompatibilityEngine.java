package com.apinexus.engine;

import static com.apinexus.engine.SpecificationParser.*;

public final class CompatibilityEngine {
    public enum Format { JSON, YAML }
    public static final int MAX_BYTES = LIMIT;

    public ComparisonReport compare(byte[] baseline, Format baseFormat, byte[] candidate, Format newFormat) {
        return new Rules(new Contract(parse(baseline, baseFormat)),
                new Contract(parse(candidate, newFormat))).evaluate();
    }
}
