package com.goldparser.cli;

import java.io.IOException;
import java.io.PrintStream;
import java.util.List;

/**
 * A CLI command (Command pattern). Each command lives in its own class and is looked up by name in a
 * {@link CommandRegistry}; to add one, implement this interface and register it.
 */
public interface Command {

    /** @return the name typed on the command line, e.g. {@code "compile"} */
    String name();

    /** @return a one-line description shown in the command list */
    String description();

    /** @return the complete text printed for {@code <command> --help} */
    String help();

    /**
     * Runs the command.
     *
     * @param args arguments after the command name (never contains {@code --help}; the runner handles it)
     * @param out  standard output
     * @param err  standard error
     * @return process exit code ({@link ExitCodes#OK} on success)
     * @throws UsageException if the arguments are invalid
     * @throws IOException    on I/O failure
     */
    int execute(List<String> args, PrintStream out, PrintStream err) throws IOException;
}
