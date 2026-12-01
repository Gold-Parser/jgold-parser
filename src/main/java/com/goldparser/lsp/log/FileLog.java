package com.goldparser.lsp.log;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Appends every trace and error, with a time stamp, to a file. */
public final class FileLog implements ServerLog {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    private final PrintWriter writer;

    /**
     * @param file the log file; its directory is created if missing, an existing file is appended to
     * @throws IOException if the file cannot be opened
     */
    public FileLog(Path file) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        writer = new PrintWriter(Files.newBufferedWriter(file, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND));
    }

    @Override
    public synchronized void trace(String line) {
        writer.println(LocalDateTime.now().format(TIME) + " " + line);
        writer.flush();
    }

    @Override
    public synchronized void error(String what, Throwable cause) {
        trace("ERROR " + what);
        if (cause != null) {
            cause.printStackTrace(writer);
            writer.flush();
        }
    }

    @Override
    public synchronized void close() {
        writer.close();
    }
}
