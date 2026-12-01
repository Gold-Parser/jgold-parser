package com.goldparser.lsp.log;

import com.goldparser.lsp.LspOptions;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Builds the log the options ask for. */
public final class ServerLogs {
    private ServerLogs() { }

    /**
     * @param options the command-line options
     * @param console where console output goes (standard error)
     * @param pid     the process id, for the name of a file created in the log directory
     * @return a log writing to the console (errors always, traces with {@code --verbose}) and to the log file
     *         (everything), if one was asked for
     * @throws IOException if the log file cannot be opened
     */
    public static ServerLog create(LspOptions options, PrintStream console, long pid) throws IOException {
        List<ServerLog> logs = new ArrayList<>();
        logs.add(new ConsoleLog(console, options.verbose()));
        Path file = options.logFile() != null ? options.logFile()
                : options.logDir() != null ? LogFiles.inDirectory(options.logDir(), pid) : null;
        if (file != null) {
            logs.add(new FileLog(file));
            console.println("Logging to " + file.toAbsolutePath());
        }
        return new CompositeLog(logs);
    }
}
