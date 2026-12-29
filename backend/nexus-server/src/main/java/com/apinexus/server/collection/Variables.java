package com.apinexus.server.collection;

import java.util.*;
import java.util.regex.*;
import com.apinexus.server.common.Failure;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

public final class Variables {
    private static final Pattern TOKEN=Pattern.compile("\\{\\{([A-Za-z0-9_.-]+)}}");
    private final Map<String,String> values=new HashMap<>();

    public Variables(Map<String,String> workspace, Map<String,String> collection,
                     Map<String,String> environment, Map<String,String> request) {
        values.putAll(workspace);
        values.putAll(collection);
        values.putAll(environment);
        values.putAll(request);
    }

    public String expand(String text) {
        var out=new StringBuilder();
        var matcher=TOKEN.matcher(text);
        while(matcher.find()) {
            String replacement=values.get(matcher.group(1));
            if(replacement==null || out.length()+replacement.length()>1048576)
                throw new Failure(BAD_REQUEST,"Unresolved or oversized variable");
            matcher.appendReplacement(out,Matcher.quoteReplacement(replacement));
        }
        return matcher.appendTail(out).toString();
    }
}
