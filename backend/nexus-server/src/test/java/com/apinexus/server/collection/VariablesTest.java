package com.apinexus.server.collection;

import java.util.Map;
import org.junit.jupiter.api.Test;
import com.apinexus.server.common.Failure;
import static org.junit.jupiter.api.Assertions.*;

class VariablesTest {
    @Test void precedenceAndLiteralValues() {
        var vars=new Variables(Map.of("a","1","b","1","c","1","d","1"),Map.of("b","2","c","2","d","2"),
                Map.of("c","3","d","3"),Map.of("d","$4"));
        assertEquals("123$4",vars.expand("{{a}}{{b}}{{c}}{{d}}"));
        assertThrows(Failure.class,()->vars.expand("{{missing}}"));
    }
}
