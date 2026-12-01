package com.goldparser.lsp.log;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Names for log files created in a log directory. */
public final class LogFiles {
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private LogFiles() { }

    /**
     * @param dir a directory
     * @param pid the process id
     * @return {@code dir/gold-lsp-<date>-<time>-<pid>.log}, which is unique per server run
     */
    public static Path inDirectory(Path dir, long pid) {
        return dir.resolve("gold-lsp-" + LocalDateTime.now().format(STAMP) + "-" + pid + ".log");
    }
}
