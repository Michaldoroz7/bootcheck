package io.github.michaldoroz7.bootcheck.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.PrintWriter;
import java.io.StringWriter;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

class BootcheckCommandTest {

    private final StringWriter out = new StringWriter();

    private int run(String... args) {
        CommandLine cmd = new CommandLine(new BootcheckCommand());
        cmd.setOut(new PrintWriter(out));
        return cmd.execute(args);
    }

    @Test
    void versionPrintsProjectVersionFromPom() {
        int exitCode = run("--version");

        assertThat(exitCode).isZero();
        // Semver from pom.xml, e.g. "bootcheck 0.1.0-SNAPSHOT"; not pinned so releases don't break it.
        assertThat(out.toString().strip()).matches("bootcheck \\d+\\.\\d+\\.\\d+.*");
    }

    @Test
    void helpListsAllSubcommands() {
        int exitCode = run("--help");

        assertThat(exitCode).isZero();
        assertThat(out.toString()).contains("scan", "rules", "explain");
    }
}
