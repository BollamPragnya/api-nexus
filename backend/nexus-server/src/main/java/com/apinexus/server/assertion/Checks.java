package com.apinexus.server.assertion;

import com.apinexus.server.execution.Transport.Result;
import com.fasterxml.jackson.databind.*;
import com.networknt.schema.*;
import jakarta.validation.constraints.*;
import java.util.*;

public class Checks {
    public enum Type { STATUS, TIME_MS, SIZE, HEADER, BODY, JSON_PATH, SCHEMA }
    public record Rule(@NotNull Type type,@NotNull @Size(max=200) String path,
                       @NotNull @Size(max=8192) String expected) {}
    public record Check(Type type,String path,String expected,String actual,String outcome,String reason) {}
    private static final ObjectMapper JSON=new ObjectMapper();
    private static final Set<String> KEYS=Set.of("type","properties","required","items","minimum","maximum",
            "minLength","maxLength","minItems","maxItems","additionalProperties","enum","const");

    private static void local(JsonNode node,int depth) {
        if(depth>10 || !node.isObject()) throw new IllegalArgumentException();
        for(var entry:node.properties()) {
            var k=entry.getKey();
            var value=entry.getValue();
            if(!KEYS.contains(k)) throw new IllegalArgumentException();
            if(k.equals("properties")) {
                if(!value.isObject()) throw new IllegalArgumentException();
                value.forEach(child->local(child,depth+1));
            }
            if(k.equals("items") || k.equals("additionalProperties") && !value.isBoolean()) local(value,depth+1);
        }
    }

    private static JsonNode select(JsonNode node,String path) {
        if(!path.matches("\\$(\\.[a-zA-Z0-9_-]+|\\[[0-9]{1,6}])*")) throw new IllegalArgumentException();
        return node.at(path.substring(1).replace('.','/').replace('[','/').replace("]",""));
    }

    public static Check evaluate(Rule rule,Result result) {
        String expected=rule.expected();
        String actual="";
        if(result.error()!=null) return new Check(rule.type(),rule.path(),expected,"","FAILED",result.error());
        try {
            boolean pass;
            switch(rule.type()) {
                case STATUS -> {actual=""+result.status(); pass=actual.equals(expected);}
                case TIME_MS -> {actual=""+result.durationMs(); pass=result.durationMs()<=Long.parseLong(expected);}
                case SIZE -> {actual=""+result.bytes(); pass=result.bytes()<=Long.parseLong(expected);}
                case HEADER -> {
                    String value=result.headers().entrySet().stream().filter(h->h.getKey().equalsIgnoreCase(rule.path()))
                            .map(Map.Entry::getValue).findFirst().orElse(null);
                    pass=expected.equals(value);
                    actual=value==null?"absent":pass?"matched":"different";
                }
                case BODY -> {pass=result.body().contains(expected);actual=pass?"contains":"absent";}
                case JSON_PATH -> {
                    var value=select(JSON.readTree(result.body()),rule.path());
                    pass=value.isValueNode() && expected.equals(value.asText());
                    actual=value.isMissingNode()?"missing":pass?"matched":"different";
                }
                case SCHEMA -> {
                    var schema=JSON.readTree(expected);
                    local(schema,0);
                    var validator=JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7).getSchema(schema);
                    var body=JSON.readTree(result.body());
                    pass=body!=null && !body.isMissingNode() && validator.validate(body).isEmpty();
                    actual=pass?"valid":"invalid";
                }
                default -> throw new IllegalArgumentException();
            }
            return new Check(rule.type(),rule.path(),expected,actual,pass?"PASSED":"FAILED",pass?"":"Expectation unmet");
        } catch(Exception invalid) {
            return new Check(rule.type(),rule.path(),expected,"","FAILED","Invalid assertion or response");
        }
    }
}
