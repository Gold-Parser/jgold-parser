package com.goldparser.lsp.server;

import com.goldparser.lsp.analysis.Analysis;
import com.goldparser.lsp.analysis.Document;
import com.goldparser.lsp.analysis.DocumentStore;
import com.goldparser.lsp.feature.DiagnosticConverter;
import com.goldparser.lsp.json.Json;
import com.goldparser.lsp.rpc.Notifier;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Sends {@code textDocument/publishDiagnostics}. Compiling a grammar can take a moment, so it happens on a
 * background thread shortly after the last change of a document (typing does not queue up work).
 */
final class DiagnosticsPublisher implements AutoCloseable {
    private final Notifier notifier;
    private final DocumentStore store;
    private final long delayMillis;
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "gold-lsp-diagnostics");
        t.setDaemon(true);
        return t;
    });
    private final Map<String, ScheduledFuture<?>> pending = new HashMap<>();

    DiagnosticsPublisher(Notifier notifier, DocumentStore store, long delayMillis) {
        this.notifier = notifier;
        this.store = store;
        this.delayMillis = delayMillis;
    }

    /** Publishes the diagnostics of the document's current text after the delay, replacing a pending run. */
    synchronized void schedule(Document doc) {
        ScheduledFuture<?> old = pending.remove(doc.uri());
        if (old != null) {
            old.cancel(false);
        }
        pending.put(doc.uri(), executor.schedule(() -> publish(doc), delayMillis, TimeUnit.MILLISECONDS));
    }

    /** Removes the diagnostics of a closed document. */
    synchronized void clear(String uri) {
        ScheduledFuture<?> old = pending.remove(uri);
        if (old != null) {
            old.cancel(false);
        }
        notifier.notify("textDocument/publishDiagnostics", Json.object("uri", uri, "diagnostics", List.of()));
    }

    private void publish(Document doc) {
        Analysis current = store.get(doc.uri()).map(Document::analysis).orElse(null);
        if (current != doc.analysis()) {
            return;   // changed or closed meanwhile; a newer run is queued or none is needed
        }
        notifier.notify("textDocument/publishDiagnostics", Json.object("uri", doc.uri(), "version", doc.version(),
                "diagnostics", DiagnosticConverter.convert(doc.uri(), doc.analysis())));
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
