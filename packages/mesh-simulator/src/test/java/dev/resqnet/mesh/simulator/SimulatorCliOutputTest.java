package dev.resqnet.mesh.simulator;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import dev.resqnet.mesh.simulator.json.Json;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

@Isolated
class SimulatorCliOutputTest {
    @Test
    void dashWritesOnlyTheReportToStdout() {
        Result result = run("--messages", "2", "--rounds", "3", "--out", "-",
                "--gateway-token", "dummy-test-value");

        assertThat(result.exitCode()).isZero();
        assertThat(result.out()).doesNotContain("Nodes:", "Wrote ", "dummy-test-value");
        assertThat(Json.parseObject(result.out())).containsKeys("simulation", "events");
        assertThat(result.err()).contains("Nodes:").doesNotContain("dummy-test-value");
    }

    @Test
    void quietStdoutMatchesTheFileReport(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("nested/report.json");
        Result saved = run("--messages", "2", "--rounds", "3", "--quiet", "--out", file.toString());
        Result piped = run("--messages", "2", "--rounds", "3", "--quiet", "--out", "-");

        assertThat(saved.exitCode()).isZero();
        assertThat(saved.out()).contains("Nodes:", "Wrote " + file.toAbsolutePath());
        assertThat(saved.err()).isEmpty();
        assertThat(piped.exitCode()).isZero();
        var stored = Json.parseObject(Files.readString(file));
        assertThat(Json.parseObject(piped.out())).containsOnlyKeys(stored.keySet())
                .containsEntry("simulation", stored.get("simulation"))
                .containsEntry("outcome", stored.get("outcome"));
    }

    @Test
    void failedPublishDoesNotMixTheResponseIntoThePipeline() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                exchange.getRequestBody().readAllBytes();
                byte[] body = "echo: dummy-test-value".getBytes(UTF_8);
                exchange.sendResponseHeaders(400, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        try {
            Result result = run("--messages", "2", "--rounds", "3", "--out", "-",
                    "--gateway", "http://127.0.0.1:" + server.getAddress().getPort(),
                    "--gateway-token", "dummy-test-value");

            assertThat(result.exitCode()).isEqualTo(3);
            assertThat(Json.parseObject(result.out())).containsKey("events");
            assertThat(result.out()).doesNotContain("dummy-test-value");
            assertThat(result.err()).contains("Gateway publish failed").doesNotContain("dummy-test-value");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void invalidFileDestinationRemainsAnError(@TempDir Path dir) {
        Result result = run("--messages", "2", "--rounds", "3", "--out", dir.toString());

        assertThat(result.exitCode()).isEqualTo(4);
        assertThat(result.err()).contains("simulation failed");
        assertThat(result.out()).doesNotContain("Wrote ");
    }

    @Test
    void missingOutputArgumentLeavesStdoutEmpty() {
        Result result = run("--out");
        assertThat(result.exitCode()).isEqualTo(2);
        assertThat(result.out()).isEmpty();
        assertThat(result.err()).contains("--out");
    }

    private record Result(int exitCode, String out, String err) {}

    private static Result run(String... args) {
        PrintStream stdout = System.out;
        PrintStream stderr = System.err;
        var out = new ByteArrayOutputStream();
        var err = new ByteArrayOutputStream();
        try (var output = new PrintStream(out, true, UTF_8);
             var errors = new PrintStream(err, true, UTF_8)) {
            System.setOut(output);
            System.setErr(errors);
            int code = SimulatorCli.run(args);
            return new Result(code, out.toString(UTF_8), err.toString(UTF_8));
        } finally {
            System.setOut(stdout);
            System.setErr(stderr);
        }
    }
}
