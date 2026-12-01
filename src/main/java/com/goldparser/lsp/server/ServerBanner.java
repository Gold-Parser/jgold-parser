package com.goldparser.lsp.server;

import com.goldparser.lsp.LspOptions;
import java.util.List;

/** The lines {@code --verbose} prints when the server starts. */
public final class ServerBanner {
    private ServerBanner() { }

    /**
     * @param options the command-line options
     * @param port    the TCP port actually bound, or {@code -1} for standard input / output
     * @return server and Java version, OS, process id, working directory, transport, host and port
     */
    public static List<String> lines(LspOptions options, int port) {
        boolean tcp = options.tcp();
        return List.of(
                ServerInfo.NAME + " " + ServerInfo.VERSION,
                "Java:              " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor")
                        + ")",
                "OS:                " + System.getProperty("os.name") + " " + System.getProperty("os.version") + " "
                        + System.getProperty("os.arch"),
                "Process id:        " + ProcessHandle.current().pid(),
                "Working directory: " + System.getProperty("user.dir"),
                "Transport:         " + options.transport(),
                "Host:              " + (tcp ? options.host() : "-"),
                "Port:              " + (tcp ? String.valueOf(port) : "-"));
    }
}
