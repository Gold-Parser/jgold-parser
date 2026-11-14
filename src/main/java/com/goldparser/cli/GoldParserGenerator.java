package com.goldparser.cli;

/** Entry point of the {@code gold-parser-generator} command-line tool. */
public final class GoldParserGenerator {

    private GoldParserGenerator() { }

    /** @param args command line; see {@code --help} */
    public static void main(String[] args) {
        // Pebble logs through SLF4J; without a logging backend SLF4J prints three warning lines on every run.
        // Quiet that unless the user asked for something else.
        System.setProperty("slf4j.internal.verbosity", System.getProperty("slf4j.internal.verbosity", "ERROR"));
        int exitCode = new CommandLineRunner(CommandRegistry.withDefaults(), System.out, System.err).run(args);
        System.exit(exitCode);
    }
}
