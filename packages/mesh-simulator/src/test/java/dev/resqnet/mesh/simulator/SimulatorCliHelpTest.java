package dev.resqnet.mesh.simulator;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

@Isolated
@DisplayName("Simulator CLI help")
class SimulatorCliHelpTest {

    private record Result(int exitCode, String stdout, String stderr) {
    }

    private Result runCli(String... args) {
        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();

        try (PrintStream stdout = new PrintStream(out, true, StandardCharsets.UTF_8);
                PrintStream stderr = new PrintStream(err, true, StandardCharsets.UTF_8)) {

            System.setOut(stdout);
            System.setErr(stderr);

            int exitCode = SimulatorCli.run(args);

            return new Result(exitCode,
                    out.toString(StandardCharsets.UTF_8),
                    err.toString(StandardCharsets.UTF_8));
        } finally {
            System.setOut(originalOut);
            System.setErr(originalErr);
        }
    }

    @Test
    void longHelpDisplaysUsage() {
        Result result = runCli("--help");

        assertThat(result.exitCode()).isZero();
        assertThat(result.stdout()).contains("Usage:");
        assertThat(result.stderr()).isEmpty();
    }

    @Test
    void shortHelpDisplaysUsage() {
        Result result = runCli("-h");

        assertThat(result.exitCode()).isZero();
        assertThat(result.stdout()).contains("Usage:");
        assertThat(result.stderr()).isEmpty();
    }

    @Test
    void noArgumentsDisplaysUsageAndReturnsOne() {
        Result result = runCli();

        assertThat(result.exitCode()).isEqualTo(1);
        assertThat(result.stdout()).contains("Usage:");
        assertThat(result.stderr()).isEmpty();
    }

    @Test
    void unknownOptionReturnsError() {
        Result result = runCli("--unknown");

        assertThat(result.exitCode()).isEqualTo(2);
        assertThat(result.stdout()).isEmpty();
        assertThat(result.stderr())
                .contains("unknown option: --unknown", "Usage:");
    }

    @Test
    void helpTakesPriorityOverUnknownOptions() {
        Result result = runCli("--unknown", "--help");

        assertThat(result.exitCode()).isZero();
        assertThat(result.stdout()).isEqualTo(runCli("--help").stdout());
        assertThat(result.stderr()).isEmpty();
    }

    @Test
    void helpDoesNotRunSimulationOrCreateReport(@TempDir Path tempDir) {
        Path report = tempDir.resolve("report.json");

        Result result = runCli("--out", report.toString(), "--help");

        assertThat(result.exitCode()).isZero();
        assertThat(result.stdout()).contains("Usage:")
                .doesNotContain("Nodes:", "Wrote ");
        assertThat(result.stderr()).isEmpty();
        assertThat(report).doesNotExist();
    }
}