package com.goldparser.lsp.log;

import java.util.List;

/** Passes everything on to several logs. */
public final class CompositeLog implements ServerLog {
    private final List<ServerLog> logs;

    /** @param logs the logs to write to */
    public CompositeLog(List<ServerLog> logs) {
        this.logs = List.copyOf(logs);
    }

    @Override
    public void trace(String line) {
        logs.forEach(l -> l.trace(line));
    }

    @Override
    public void error(String what, Throwable cause) {
        logs.forEach(l -> l.error(what, cause));
    }

    @Override
    public void close() {
        logs.forEach(ServerLog::close);
    }
}
