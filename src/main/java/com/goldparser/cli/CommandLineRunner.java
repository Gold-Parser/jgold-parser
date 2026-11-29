package com.goldparser.cli;

import com.goldparser.generator.GrammarCompilationException;
import com.goldparser.grammar.GrammarSyntaxException;
import com.goldparser.template.TemplateException;
import java.io.IOException;
import java.io.PrintStream;
import java.util.List;
import java.util.Optional;

/**
 * Dispatches a command line to a registered {@link Command}, handles {@code --help}, and converts failures into
 * messages and exit codes. Kept separate from {@code main} so it can be tested without exiting the JVM.
 */
public final class CommandLineRunner {
    /** The program name shown in usage text. */
    public static final String PROGRAM = "gold-parser-generator";

    private final CommandRegistry registry;
    private final PrintStream out;
    private final PrintStream err;

    /**
     * @param registry available commands
     * @param out      standard output
     * @param err      standard error
     */
    public CommandLineRunner(CommandRegistry registry, PrintStream out, PrintStream err) {
        this.registry = registry;
        this.out = out;
        this.err = err;
    }

    /**
     * @param args the command line
     * @return the process exit code
     */
    public int run(String... args) {
        if (args.length == 0) {
            err.print(usage());
            return ExitCodes.USAGE;
        }
        String name = args[0];
        if (isHelp(name)) {
            out.print(usage());
            return ExitCodes.OK;
        }
        Optional<Command> command = registry.find(name);
        if (command.isEmpty()) {
            err.println("error: unknown command '" + name + "'");
            err.println();
            err.print(usage());
            return ExitCodes.USAGE;
        }
        List<String> rest = List.of(args).subList(1, args.length);
        if (rest.stream().anyMatch(CommandLineRunner::isHelp)) {
            out.println(command.get().help());
            return ExitCodes.OK;
        }
        return execute(command.get(), rest);
    }

    private int execute(Command command, List<String> args) {
        try {
            return command.execute(args, out, err);
        } catch (UsageException e) {
            err.println("error: " + e.getMessage());
            err.println("Run '" + PROGRAM + " " + command.name() + " --help' for details.");
            return ExitCodes.USAGE;
        } catch (GrammarCompilationException e) {
            err.println("error: grammar could not be compiled:");
            e.problems().forEach(p -> err.println("  " + p));
            return ExitCodes.FAILURE;
        } catch (GrammarSyntaxException | TemplateException | IOException | IllegalArgumentException e) {
            err.println("error: " + e.getMessage());
            return ExitCodes.FAILURE;
        }
    }

    private static boolean isHelp(String arg) {
        return arg.equals("--help") || arg.equals("-h") || arg.equals("help") || arg.equals("/?");
    }

    private String usage() {
        StringBuilder sb = new StringBuilder();
        sb.append("Usage: ").append(PROGRAM).append(" <command> [options]\n\nCommands:\n");
        int width = registry.all().stream().mapToInt(c -> c.name().length()).max().orElse(0);
        for (Command c : registry.all()) {
            sb.append(String.format("  %-" + width + "s   %s%n", c.name(), c.description()));
        }
        sb.append("\nRun '").append(PROGRAM).append(" <command> --help' for details.\n");
        return sb.toString();
    }
}
