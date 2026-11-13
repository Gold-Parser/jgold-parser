package com.goldparser.cli;

/** Process exit codes used by the CLI. */
public final class ExitCodes {
    /** Success. */
    public static final int OK = 0;
    /** The command ran but failed (bad grammar, unreadable file, ...). */
    public static final int FAILURE = 1;
    /** The command line itself was wrong. */
    public static final int USAGE = 2;

    private ExitCodes() { }
}
