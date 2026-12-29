package com.apinexus.server.report;

import com.apinexus.server.apiregistry.*;
import com.apinexus.server.apiregistry.RegistryService.Scope;
import com.apinexus.server.common.Failure;
import java.time.*;
import java.sql.Timestamp;
import java.util.*;
import java.io.*;
import org.apache.commons.csv.CSVFormat;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

@RestController
@RequestMapping("/api/v1/organizations/{org}/workspaces/{workspace}/reports")
public class Reports extends Scoped {
    private final JdbcClient db;
    private final RegistryService access;

    Reports(JdbcClient db, RegistryService access) {
        this.db=db; this.access=access;
    }

    @GetMapping
    Map<String,List<Map<String,Object>>> report(@ModelAttribute(value="scope",binding=false) Scope s,@RequestParam LocalDate from,@RequestParam LocalDate to) {
        access.read(s);
        if(from.isAfter(to) || from.plusYears(1).isBefore(to))
            throw new Failure(BAD_REQUEST,"Choose a date range within one year");
        Map<String,List<Map<String,Object>>> data=new LinkedHashMap<>();
        queries().forEach((key,query)->data.put(key,db.sql(query)
                .params(s.workspace(),Timestamp.from(from.atStartOfDay(ZoneOffset.UTC).toInstant()),
                        Timestamp.from(to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()))
                .query().listOfRows()));
        return data;
    }

    private Map<String,String> queries() {
        var q=new LinkedHashMap<String,String>();
        q.put("requests","""
                select count(*) as requests,count(*) filter(where status=0 or status>=400) as errors,
                  percentile_cont(0.5) within group(order by duration_ms) filter(where status>0) as p50_ms,
                  percentile_cont(0.95) within group(order by duration_ms) filter(where status>0) as p95_ms
                from executions where workspace_id=? and started>=? and started<?
                """);
        q.put("tests","""
                select count(*) as runs,coalesce(sum(passed),0) as passed,coalesce(sum(failed),0) as failed,
                       coalesce(sum(skipped),0) as skipped,round(100.0*sum(passed)/nullif(sum(passed+failed),0),2) as pass_rate
                from suite_runs where workspace_id=? and started>=? and started<?
                """);
        q.put("health","""
                select count(*) as checks,round(100.0*avg(ok::int),2) as availability
                from job_runs r join jobs j on r.job_id=j.id where j.workspace_id=? and started>=? and started<?
                  and definition->>'kind'='HEALTH'
                """);
        q.put("trends","""
                select (started at time zone 'UTC')::date::text as day,count(*) as requests,
                  count(*) filter(where status=0 or status>=400) as errors
                from executions where workspace_id=? and started>=? and started<? group by 1 order by 1
                """);
        q.put("findings","""
                select f->>'severity' as severity,f->>'rule' as rule,count(*) as findings
                from comparisons cross join lateral jsonb_array_elements(report->'comparison'->'findings') f
                where workspace_id=? and created_at>=? and created_at<? group by 1,2 order by 3 desc,1,2
                """);
        q.put("releases","""
                select decision,count(*) as checks from release_checks
                where workspace_id=? and checked_at>=? and checked_at<? group by decision order by decision
                """);
        q.put("activity","""
                select occurred_at at time zone 'UTC' as time_utc,action,detail from tenant_activity
                where workspace_id=? and occurred_at>=? and occurred_at<? order by occurred_at desc,id desc limit 20
                """);
        return q;
    }

    static String cell(Object value) {
        String text=Objects.toString(value,"");
        return text.stripLeading().matches("(?s)^[=+@\\-].*") || text.startsWith("\t") ||
                text.startsWith("\r") || text.startsWith("\n") ? "'"+text:text;
    }

    @GetMapping(value="/csv",produces="text/csv;charset=UTF-8")
    String csv(@ModelAttribute(value="scope",binding=false) Scope s,@RequestParam LocalDate from,@RequestParam LocalDate to) throws IOException {
        var output=new StringWriter();
        try(var printer=CSVFormat.DEFAULT.print(output)) {
            printer.printRecord("section","row","field","value");
            for(var section:report(s,from,to).entrySet()) {
                int row=0;
                for(var record:section.getValue()) {
                    row++;
                    for(var item:record.entrySet()) printer.printRecord(section.getKey(),row,item.getKey(),cell(item.getValue()));
                }
            }
        }
        return output.toString();
    }
}
