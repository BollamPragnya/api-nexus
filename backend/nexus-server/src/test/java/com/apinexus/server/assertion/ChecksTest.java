package com.apinexus.server.assertion;

import com.apinexus.server.execution.Transport.Result;
import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import static org.junit.jupiter.api.Assertions.*;

class ChecksTest {
    @ParameterizedTest @EnumSource(Checks.Type.class)
    void bothOutcomes(Checks.Type type) {
        var result=new Result(200,50,12,Map.of("Test","yes"),"{\"id\":[1]}",null);
        String path=type==Checks.Type.HEADER?"test":"$.id[0]";
        String good=switch(type) {
            case STATUS -> "200";
            case TIME_MS -> "50";
            case SIZE -> "12";
            case HEADER -> "yes";
            case BODY -> "id";
            case JSON_PATH -> "1";
            case SCHEMA -> "{\"type\":\"object\",\"required\":[\"id\"]}";
        };
        String bad=type==Checks.Type.SCHEMA?"{\"type\":\"array\"}":"0";
        assertEquals("PASSED",Checks.evaluate(new Checks.Rule(type,path,good),result).outcome());
        assertEquals("FAILED",Checks.evaluate(new Checks.Rule(type,path,bad),result).outcome());
        if(type==Checks.Type.SCHEMA) {
            for(String unsafe:new String[]{"{\"$ref\":\"https://example.invalid\"}","{\"pattern\":\".*\"}"})
                assertEquals("FAILED",Checks.evaluate(new Checks.Rule(type,path,unsafe),result).outcome());
        }
    }
}
