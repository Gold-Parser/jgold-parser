package com.goldparser.cli;

/** Entry point of the {@code gold-parser-generator} command-line tool. */
public final class GoldParserGenerator {

    private GoldParserGenerator() { }

    /** @param args command line; see {@code --help} */
    public static void main(String[] args) {
        int exitCode = new CommandLineRunner(CommandRegistry.withDefaults(), System.out, System.err).run(args);
        System.exit(exitCode);
    }
}
