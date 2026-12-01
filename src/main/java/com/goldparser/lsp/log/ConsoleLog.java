package com.goldparser.lsp.log;

import java.io.PrintStream;

/** Writes to a stream (standard error: standard output carries the protocol). Errors always, traces only if verbose. */
public final class ConsoleLog implements ServerLog {
    private final PrintStream stream;
    private final boolean verbose;

    /**
     * @param stream  where to write
     * @param verbose whether to write traces too
     */
    public ConsoleLog(PrintStream stream, boolean verbose) {
        this.stream = stream;
        this.verbose = verbose;
    }

    @Override
    public synchronized void trace(String line) {
        if (verbose) {
            stream.println(line);
            stream.flush();
        }
    }

    @Override
    public synchronized void error(String what, Throwable cause) {
        stream.println("error: " + what + (cause == null ? "" : ": " + cause));
        stream.flush();
    }
}
