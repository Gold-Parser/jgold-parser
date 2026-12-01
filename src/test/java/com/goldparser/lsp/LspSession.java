package com.goldparser.lsp;

import com.goldparser.lsp.json.Json;
import com.goldparser.lsp.json.JsonObject;
import com.goldparser.lsp.log.ServerLog;
import com.goldparser.lsp.rpc.MessageReader;
import com.goldparser.lsp.server.LspServer;
import com.goldparser.lsp.transport.Connection;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** A language server running in a thread of the test, talking over pipes. */
final class LspSession implements AutoCloseable {
    private final PipedOutputStream toServer = new PipedOutputStream();
    private final BlockingQueue<JsonObject> fromServer = new LinkedBlockingQueue<>();
    private final Thread server;
    private volatile int exitCode = -1;
    private int nextId = 1;

    LspSession() throws IOException {
        PipedInputStream serverIn = new PipedInputStream(toServer, 1 << 16);
        PipedOutputStream serverOut = new PipedOutputStream();
        PipedInputStream clientIn = new PipedInputStream(serverOut, 1 << 16);
        Connection connection = new Connection() {
            @Override
            public InputStream in() {
                return serverIn;
            }

            @Override
            public OutputStream out() {
                return serverOut;
            }

            @Override
            public void close() { }
        };
        server = new Thread(() -> exitCode = new LspServer(connection, ServerLog.NONE, 0).run(), "test-server");
        server.setDaemon(true);
        server.start();
        Thread reader = new Thread(() -> {
            MessageReader r = new MessageReader(clientIn);
            try {
                while (true) {
                    var next = r.read();
                    if (next.isEmpty()) {
                        return;
                    }
                    fromServer.add(Json.parseObject(next.get()));
                }
            } catch (IOException e) {
                // the pipe closed
            }
        }, "test-client-reader");
        reader.setDaemon(true);
        reader.start();
    }

    void sendRaw(String json) throws IOException {
        byte[] body = json.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        toServer.write(("Content-Length: " + body.length + "\r\n\r\n").getBytes());
        toServer.write(body);
        toServer.flush();
    }

    void notify(String method, Object params) throws IOException {
        toServer.write(LspTestSupport.frame(LspTestSupport.notification(method, params)));
        toServer.flush();
    }

    /** Sends a request and returns its response, skipping notifications that arrive first. */
    JsonObject request(String method, Object params) throws Exception {
        int id = nextId++;
        toServer.write(LspTestSupport.frame(LspTestSupport.request(id, method, params)));
        toServer.flush();
        while (true) {
            JsonObject m = next();
            if (m.has("id") && !m.has("method")) {
                return m;
            }
        }
    }

    /** @return the next message from the server; fails after five seconds */
    JsonObject next() throws InterruptedException {
        JsonObject m = fromServer.poll(5, TimeUnit.SECONDS);
        if (m == null) {
            throw new AssertionError("the server sent nothing for 5 seconds");
        }
        return m;
    }

    /** @return the next message that is the given notification */
    JsonObject nextNotification(String method) throws InterruptedException {
        while (true) {
            JsonObject m = next();
            if (m.string("method").filter(method::equals).isPresent()) {
                return m;
            }
        }
    }

    void open(String uri, String text) throws IOException {
        notify("textDocument/didOpen", Json.object("textDocument",
                Json.object("uri", uri, "languageId", "gold", "version", 1, "text", text)));
    }

    /** @return the exit code after the server stopped */
    int waitForExit() throws InterruptedException {
        server.join(5000);
        return exitCode;
    }

    static Map<String, Object> doc(String uri) {
        return Json.object("uri", uri);
    }

    @Override
    public void close() throws IOException {
        toServer.close();
    }
}
