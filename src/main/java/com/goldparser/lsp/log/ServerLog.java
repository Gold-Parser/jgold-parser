package com.goldparser.lsp.log;

/** Where the language server writes what it does, for debugging. */
public interface ServerLog extends AutoCloseable {

    /** A log that discards everything. */
    ServerLog NONE = new ServerLog() { };

    /** @param line a trace line such as a banner or {@code <- textDocument/hover} */
    default void trace(String line) { }

    /**
     * @param what  what went wrong
     * @param cause the exception, or {@code null}
     */
    default void error(String what, Throwable cause) { }

    @Override
    default void close() { }
}
