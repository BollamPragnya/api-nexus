package com.apinexus.server.execution;

import com.apinexus.server.security.outbound.Destination;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import javax.net.ssl.SSLException;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.*;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.stereotype.Component;
import static java.nio.charset.StandardCharsets.UTF_8;

@Component
public class Transport {
    public record Input(String method, String url, Map<String,String> headers, String media,
                        String body, int timeout) {}
    public record Result(int status, long durationMs, int bytes, Map<String,String> headers,
                         String body, String error) {}
    private static final int LIMIT = 2097152;
    private static final Set<String> METHODS = Set.of("GET","HEAD","POST","PUT","PATCH","DELETE","OPTIONS");
    private static final Set<String> RESERVED = Set.of("host","content-length","transfer-encoding","connection",
            "upgrade","expect","te","trailer","accept-encoding","content-type","proxy-authorization","proxy-connection");
    private final Destination policy;
    private final ThreadPoolExecutor pool = new ThreadPoolExecutor(0,32,30,TimeUnit.SECONDS,
            new SynchronousQueue<>(),Thread.ofVirtual().factory(),new ThreadPoolExecutor.AbortPolicy());

    public Transport(Destination policy) { this.policy=policy; }

    public Result send(Input in) {
        long start=System.nanoTime();
        String error;
        var active=new AtomicReference<HttpUriRequestBase>();
        Future<Result> task=null;
        try {
            if (in.timeout()<1 || in.timeout()>10000 || !METHODS.contains(in.method())
                || in.headers()==null || in.headers().size()>64 || in.body()==null || in.url()==null
                || in.body().getBytes(UTF_8).length>1048576 || in.headers().toString().length()>16384
                || !Set.of("application/json","text/plain","application/xml","application/x-www-form-urlencoded").contains(in.media()))
                throw new IllegalArgumentException();
            task=pool.submit(()->exchange(in,active,start));
            return task.get(in.timeout(),TimeUnit.MILLISECONDS);
        } catch (TimeoutException | InterruptedException e) {
            if (task!=null) task.cancel(true);
            if (active.get()!=null) active.get().cancel();
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            error="TIMEOUT";
        } catch (ExecutionException e) {
            var cause=e.getCause();
            error=cause instanceof SSLException?"TLS":cause instanceof SocketTimeoutException?"TIMEOUT":
                    cause instanceof IllegalArgumentException?"BLOCKED":"CONNECTION";
        } catch (RejectedExecutionException e) { error="BUSY"; }
        catch (IllegalArgumentException | NullPointerException e) { error="INVALID"; }
        return new Result(0,elapsed(start),0,Map.of(),"",error);
    }

    private static long elapsed(long start) { return (System.nanoTime()-start)/1000000; }

    private Result exchange(Input in, AtomicReference<HttpUriRequestBase> active,long start) throws Exception {
        URI uri=URI.create(in.url());
        for(int hop=0;hop<=3;hop++) {
            var addresses=policy.resolve(uri);
            String host=uri.getHost();
            var resolver=new DnsResolver() {
                public InetAddress[] resolve(String name) throws UnknownHostException {
                    if (!host.equalsIgnoreCase(name)) throw new UnknownHostException();
                    return addresses;
                }
                public String resolveCanonicalHostname(String name) { return host; }
            };
            var timeout=Timeout.ofMilliseconds(in.timeout());
            var manager=PoolingHttpClientConnectionManagerBuilder.create().setDnsResolver(resolver)
                    .setDefaultConnectionConfig(ConnectionConfig.custom().setConnectTimeout(timeout)
                            .setSocketTimeout(timeout).build()).build();
            try(var client=HttpClients.custom().setConnectionManager(manager).disableRedirectHandling()
                    .disableAutomaticRetries().disableCookieManagement().disableContentCompression()
                    .disableAuthCaching().setDefaultRequestConfig(RequestConfig.custom()
                            .setResponseTimeout(timeout).setAuthenticationEnabled(false).build()).build()) {
                var req=new HttpUriRequestBase(in.method(),uri);
                active.set(req);
                if (Thread.currentThread().isInterrupted() || elapsed(start)>=in.timeout()) throw new SocketTimeoutException();
                for(var entry:in.headers().entrySet()) {
                    String key=entry.getKey();
                    if (!key.matches("[a-zA-Z0-9_-]{1,100}") || RESERVED.contains(key.toLowerCase(Locale.ROOT))
                            || entry.getValue()==null || !entry.getValue().matches("[ -~]*")) throw new IllegalArgumentException();
                    req.setHeader(key,entry.getValue());
                }
                if (!in.body().isEmpty()) {
                    if (Set.of("GET","HEAD").contains(in.method())) throw new IllegalArgumentException();
                    req.setEntity(new ByteArrayEntity(in.body().getBytes(UTF_8),ContentType.create(in.media(),UTF_8)));
                }
                try(var response=client.executeOpen(null,req,null)) {
                    int code=response.getCode();
                    var location=response.getFirstHeader("Location");
                    if (location!=null && Set.of(301,302,303,307,308).contains(code)) {
                        if (!Set.of("GET","HEAD").contains(in.method())) throw new IllegalArgumentException();
                        uri=policy.redirect(uri,location.getValue());
                        continue;
                    }
                    var headers=new TreeMap<String,String>(String.CASE_INSENSITIVE_ORDER);
                    for(var h:response.getHeaders()) headers.put(h.getName(),
                            h.getName().toLowerCase(Locale.ROOT).matches(".*(cookie|authorization|token|key).*")?"***":h.getValue());
                    var entity=response.getEntity();
                    byte[] data=entity==null?new byte[0]:entity.getContent().readNBytes(LIMIT+1);
                    if(data.length>LIMIT) {
                        req.cancel();
                        return new Result(0,elapsed(start),0,Map.of(),"","TOO_LARGE");
                    }
                    return new Result(code,elapsed(start),data.length,headers,new String(data,UTF_8),null);
                }
            }
        }
        throw new IllegalArgumentException();
    }
}
