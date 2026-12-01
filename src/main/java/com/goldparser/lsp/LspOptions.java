package com.goldparser.lsp;

import java.nio.file.Path;
import java.util.Optional;

/**
 * What the {@code lsp} command line asked for.
 *
 * @param port    TCP port to listen on ({@code 0} = any free port), or {@code null} for standard input / output
 * @param host    address to listen on; only meaningful with a port
 * @param verbose whether to print a banner and every message to standard error
 * @param logFile file to write all traces and errors to, or {@code null}
 * @param logDir  directory to create a new log file in, or {@code null}
 */
public record LspOptions(Integer port, String host, boolean verbose, Path logFile, Path logDir) {
    /** The address listened on when none is given: this computer only. */
    public static final String DEFAULT_HOST = "127.0.0.1";

    /** @return whether to talk over TCP instead of standard input / output */
    public boolean tcp() {
        return port != null;
    }

    /** @return the transport's name for banners: {@code stdio} or {@code tcp} */
    public String transport() {
        return tcp() ? "tcp" : "stdio";
    }

    /** @return the explicit log file, if one was asked for */
    public Optional<Path> explicitLogFile() {
        return Optional.ofNullable(logFile);
    }
}
