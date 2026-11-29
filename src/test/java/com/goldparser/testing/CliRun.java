package com.goldparser.testing;

import com.goldparser.cli.CommandLineRunner;
import com.goldparser.cli.CommandRegistry;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * One in-process run of the command line tool.
 *
 * @param code exit code
 * @param out  standard output
 * @param err  standard error
 */
public record CliRun(int code, String out, String err) {

    /** @return the result of running the tool with {@code args} */
    public static CliRun run(String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = new CommandLineRunner(CommandRegistry.withDefaults(),
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8)).run(args);
        return new CliRun(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    /** Writes {@code grm} to {@code name} in a fresh temporary directory and returns the path. */
    public static Path grammarFile(String name, String grm) throws IOException {
        Path dir = Files.createTempDirectory("goldtest");
        Path file = dir.resolve(name);
        Files.writeString(file, grm);
        return file;
    }
}
