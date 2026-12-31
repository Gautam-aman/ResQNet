package dev.resqnet.mesh.simulator;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

@Isolated
class SimulatorCliTest {

    @Test
    void listsOnlyCanonicalNamesInStableOrder() {
        Result result = run("--list-topologies");

        assertThat(result.exitCode()).isZero();
        assertThat(result.out().lines()).containsExactly(
                "line", "ring", "star", "mesh", "two-cluster", "random");
        assertThat(result.err()).isEmpty();
    }

    @Test
    void helpStillTakesPrecedence() {
        Result result = run("--list-topologies", "--help", "--unknown");

        assertThat(result.exitCode()).isZero();
        assertThat(result.out()).contains("Usage:", "--list-topologies");
        assertThat(result.err()).isEmpty();
    }

    @Test
    void rejectsSimulationOptionsAndUnknownArgumentsInEitherOrder() {
        assertRejected("--nodes", "8", "--list-topologies");
        assertRejected("--list-topologies", "--quiet");
        assertRejected("--list-topologies", "--unknown");
        assertRejected("--list-topologies", "--list-topologies");
    }

    @Test
    void doesNotWriteReportsOrContactAGateway(@TempDir Path directory) throws IOException {
        Path report = directory.resolve("report.json");
        assertRejected("--list-topologies", "--out", report.toString());
        assertThat(report).doesNotExist();

        AtomicInteger requests = new AtomicInteger();
        HttpServer gateway = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        gateway.createContext("/", exchange -> {
            requests.incrementAndGet();
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        gateway.start();
        try {
            assertRejected("--gateway", "http://127.0.0.1:" + gateway.getAddress().getPort(),
                    "--gateway-token", "test", "--list-topologies");
            assertThat(requests.get()).isZero();
        } finally {
            gateway.stop(0);
        }
    }

    private static void assertRejected(String... args) {
        Result result = run(args);
        assertThat(result.exitCode()).isEqualTo(2);
        assertThat(result.out()).isEmpty();
        assertThat(result.err()).contains("--list-topologies", "alone");
    }

    private record Result(int exitCode, String out, String err) {}

    private static Result run(String... args) {
        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(out, true, UTF_8));
            System.setErr(new PrintStream(err, true, UTF_8));
            int exitCode = SimulatorCli.run(args);
            return new Result(exitCode, out.toString(UTF_8), err.toString(UTF_8));
        } finally {
            System.setOut(originalOut);
            System.setErr(originalErr);
        }
    }
}
