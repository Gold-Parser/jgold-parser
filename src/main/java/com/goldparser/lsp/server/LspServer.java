package com.goldparser.lsp.server;

import com.goldparser.lsp.analysis.DocumentStore;
import com.goldparser.lsp.log.ServerLog;
import com.goldparser.lsp.rpc.MessageReader;
import com.goldparser.lsp.rpc.MessageWriter;
import com.goldparser.lsp.rpc.RpcConnection;
import com.goldparser.lsp.transport.Connection;

/** The language server for GOLD grammar ({@code .grm}) files: serves one client until it exits. */
public final class LspServer {
    /** Milliseconds to wait after the last change of a document before its diagnostics are computed. */
    public static final long DEFAULT_DIAGNOSTICS_DELAY = 200;

    private final Connection connection;
    private final ServerLog log;
    private final long diagnosticsDelay;

    /**
     * @param connection       the client
     * @param log              receives traces and errors
     * @param diagnosticsDelay milliseconds between the last change and publishing its diagnostics
     */
    public LspServer(Connection connection, ServerLog log, long diagnosticsDelay) {
        this.connection = connection;
        this.log = log;
        this.diagnosticsDelay = diagnosticsDelay;
    }

    /** @return the process exit code: 0 if the client shut the server down before {@code exit}, else 1 */
    public int run() {
        RpcConnection rpc = new RpcConnection(new MessageReader(connection.in()),
                new MessageWriter(connection.out()), log);
        Lifecycle lifecycle = new Lifecycle();
        DocumentStore store = new DocumentStore();
        try (DiagnosticsPublisher diagnostics = new DiagnosticsPublisher(rpc, store, diagnosticsDelay)) {
            rpc.onRequest("initialize", params -> {
                lifecycle.initialized();
                return Capabilities.initializeResult();
            });
            rpc.onNotification("initialized", params -> { });
            rpc.onRequest("shutdown", params -> {
                lifecycle.shutdown();
                return null;
            });
            rpc.onNotification("exit", params -> rpc.stop());
            new DocumentHandlers(store, diagnostics).register(rpc, lifecycle);
            new FeatureHandlers(store, lifecycle, rpc).register();
            rpc.run();
        }
        return lifecycle.exitCode();
    }
}
