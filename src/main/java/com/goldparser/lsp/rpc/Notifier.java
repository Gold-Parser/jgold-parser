package com.goldparser.lsp.rpc;

/** Sends notifications to the client. */
@FunctionalInterface
public interface Notifier {
    /**
     * @param method the notification method, e.g. {@code textDocument/publishDiagnostics}
     * @param params its parameters: a JSON value in plain Java form
     */
    void notify(String method, Object params);
}
