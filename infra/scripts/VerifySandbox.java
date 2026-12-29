import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/** Run from the repository root with java infra/scripts/VerifySandbox.java. */
class VerifySandbox {
    public static void main(String[] args) throws Exception {
        int port = args.length == 0 ? 8081 : Integer.parseInt(args[0]);
        var jar = Path.of("api-sandbox/target/nexus-sandbox-0.0.1-SNAPSHOT.jar");
        try (var probe = new ServerSocket(port, 1, InetAddress.getByName("127.0.0.1"))) {
            if (!Files.isRegularFile(jar)) throw new IllegalStateException("Build the sandbox first");
        }
        var process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-jar", jar.toString(), "--server.port=" + port).inheritIO().start();
        try (var client = HttpClient.newHttpClient()) {
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/products/1"))
                    .timeout(Duration.ofSeconds(3)).GET().build();
            for (int attempt = 0; attempt < 60 && process.isAlive(); attempt++) {
                Thread.sleep(1000);
                try {
                    var result = client.send(request, HttpResponse.BodyHandlers.ofString());
                    if (result.statusCode() == 200 && result.body().contains("\"priceCents\":850")) {
                        System.out.println("Packaged sandbox seed verified on 127.0.0.1:" + port);
                        return;
                    }
                    throw new IllegalStateException("Unexpected product response");
                } catch (ConnectException pending) {
                    // The embedded server is still starting.
                }
            }
            throw new IllegalStateException("Sandbox did not start");
        } finally {
            process.destroy();
            if (!process.waitFor(10, TimeUnit.SECONDS)) process.destroyForcibly().waitFor();
        }
    }
}
