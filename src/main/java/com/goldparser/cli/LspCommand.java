package com.goldparser.cli;

import com.goldparser.lsp.LspOptions;
import com.goldparser.lsp.log.ServerLog;
import com.goldparser.lsp.log.ServerLogs;
import com.goldparser.lsp.server.LspServer;
import com.goldparser.lsp.server.ServerBanner;
import com.goldparser.lsp.transport.Connection;
import com.goldparser.lsp.transport.StdioTransport;
import com.goldparser.lsp.transport.TcpTransport;
import com.goldparser.lsp.transport.Transport;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** {@code lsp}: a language server for GOLD grammar ({@code .grm}) files. */
public final class LspCommand implements Command {
    private static final Set<String> VALUE_OPTIONS = Set.of("--port", "--host", "--log-file", "--log-dir");
    private static final Set<String> FLAGS = Set.of("--stdio", "-v", "--verbose");
    private static final int MAX_PORT = 65535;

    private final InputStream stdin;

    /** Creates the command reading the client's messages from {@link System#in}. */
    public LspCommand() {
        this(System.in);
    }

    /** @param stdin where the client's messages come from in standard input / output mode */
    public LspCommand(InputStream stdin) {
        this.stdin = stdin;
    }

    @Override
    public String name() {
        return "lsp";
    }

    @Override
    public String description() {
        return "Language server (LSP) for GOLD grammar (.grm) files";
    }

    @Override
    public String help() {
        return """
                Language server for GOLD grammar (.grm) files, for any editor that speaks the Language Server
                Protocol: diagnostics, go to definition, find references, rename, completion, quick fixes, hover,
                outline and workspace symbols, formatting and semantic highlighting (see docs/lsp.md).

                Usage: %s lsp [options]

                Options:
                  --stdio               Talk LSP on standard input / output (the default without --port)
                  --port <n>            Listen for one TCP client on port n instead (0 picks a free port and prints it)
                  --host <name>         Address to listen on with --port (default %s: only this computer)
                  -v, --verbose         Print a banner (versions, OS, process id, working directory, transport, host,
                                        port) and every message (<- method, -> response (id n)) to standard error
                  --log-file <file>     Also write the banner, every message and all errors to this file
                  --log-dir <dir>       Like --log-file, in a new file named gold-lsp-<date>-<time>-<pid>.log there
                  -h, --help, /?        Displays this help screen

                With standard input / output nothing but protocol messages is written to standard output; diagnostics
                of the server itself go to standard error.

                Exit code: 0 = the client shut the server down and exited, 1 = it ended without a shutdown or the
                server failed, 2 = usage error.
                """.formatted(CommandLineRunner.PROGRAM, LspOptions.DEFAULT_HOST);
    }

    @Override
    public int execute(List<String> args, PrintStream out, PrintStream err) throws IOException {
        LspOptions options = parse(args);
        long pid = ProcessHandle.current().pid();
        try (ServerLog log = ServerLogs.create(options, err, pid)) {
            Transport transport = options.tcp()
                    ? new TcpTransport(options.host(), options.port(), port -> listening(options, port, out, log))
                    : new StdioTransport(stdin, out);
            if (!options.tcp()) {
                ServerBanner.lines(options, -1).forEach(log::trace);
            }
            try (Connection connection = transport.open()) {
                return new LspServer(connection, log, LspServer.DEFAULT_DIAGNOSTICS_DELAY).run() == 0
                        ? ExitCodes.OK : ExitCodes.FAILURE;
            }
        }
    }

    private static void listening(LspOptions options, int port, PrintStream out, ServerLog log) {
        ServerBanner.lines(options, port).forEach(log::trace);
        out.println("Listening on " + options.host() + ":" + port);
        out.flush();
    }

    private static LspOptions parse(List<String> args) {
        Arguments parsed = Arguments.parse(args, VALUE_OPTIONS, FLAGS);
        parsed.requirePositionals();
        boolean stdio = parsed.flag("--stdio");
        if (stdio && parsed.value("--port").isPresent()) {
            throw new UsageException("--stdio and --port cannot be used together");
        }
        if (parsed.value("--host").isPresent() && parsed.value("--port").isEmpty()) {
            throw new UsageException("--host needs --port");
        }
        if (parsed.value("--log-file").isPresent() && parsed.value("--log-dir").isPresent()) {
            throw new UsageException("--log-file and --log-dir cannot be used together");
        }
        return new LspOptions(parsed.value("--port").map(LspCommand::port).orElse(null),
                parsed.value("--host").orElse(LspOptions.DEFAULT_HOST), parsed.flag("-v", "--verbose"),
                parsed.value("--log-file").map(Path::of).orElse(null),
                parsed.value("--log-dir").map(Path::of).orElse(null));
    }

    private static int port(String text) {
        try {
            int port = Integer.parseInt(text.strip());
            if (port >= 0 && port <= MAX_PORT) {
                return port;
            }
        } catch (NumberFormatException e) {
            // reported below
        }
        throw new UsageException("Invalid port '" + text + "' (use 0 to " + MAX_PORT + ")");
    }
}
