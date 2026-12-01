package com.goldparser.lsp.rpc;

import com.goldparser.lsp.json.Json;
import com.goldparser.lsp.json.JsonObject;
import com.goldparser.lsp.log.ServerLog;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * A JSON-RPC 2.0 endpoint: reads messages, runs the handler registered for each method and writes the answers.
 * Messages are handled one at a time, in the order they arrive.
 */
public final class RpcConnection implements Notifier {
    private final MessageReader reader;
    private final MessageWriter writer;
    private final ServerLog log;
    private final Map<String, RequestHandler> requests = new HashMap<>();
    private final Map<String, NotificationHandler> notifications = new HashMap<>();
    private volatile boolean stopped;

    /**
     * @param reader where messages come from
     * @param writer where answers and notifications go
     * @param log    receives a trace line per message and every failure
     */
    public RpcConnection(MessageReader reader, MessageWriter writer, ServerLog log) {
        this.reader = reader;
        this.writer = writer;
        this.log = log;
    }

    /** @return this connection */
    public RpcConnection onRequest(String method, RequestHandler handler) {
        requests.put(method, handler);
        return this;
    }

    /** @return this connection */
    public RpcConnection onNotification(String method, NotificationHandler handler) {
        notifications.put(method, handler);
        return this;
    }

    /** Ends {@link #run()} after the message being handled. */
    public void stop() {
        stopped = true;
    }

    /** Handles messages until the stream ends or {@link #stop()} is called. */
    public void run() {
        while (!stopped) {
            Optional<String> text;
            try {
                text = reader.read();
            } catch (IOException e) {
                log.error("cannot read a message", e);
                return;
            }
            if (text.isEmpty()) {
                log.trace("-- end of input");
                return;
            }
            handle(text.get());
        }
    }

    @Override
    public void notify(String method, Object params) {
        log.trace("-> " + method);
        send(Json.object("jsonrpc", "2.0", "method", method, "params", params));
    }

    private void handle(String text) {
        JsonObject message;
        try {
            message = Json.parseObject(text);
        } catch (IllegalArgumentException e) {
            log.error("invalid message", e);
            sendError(null, ErrorCodes.PARSE_ERROR, e.getMessage());
            return;
        }
        Optional<String> method = message.string("method");
        if (method.isEmpty()) {
            return;   // a response to a request of ours: the server sends none
        }
        JsonObject params = message.object("params");
        if (message.has("id")) {
            request(message.get("id"), method.get(), params);
        } else {
            notification(method.get(), params);
        }
    }

    private void request(Object id, String method, JsonObject params) {
        log.trace("<- " + method + " (id " + id + ")");
        RequestHandler handler = requests.get(method);
        if (handler == null) {
            sendError(id, ErrorCodes.METHOD_NOT_FOUND, "Method not found: " + method);
            return;
        }
        try {
            Object result = handler.handle(params);
            log.trace("-> response (id " + id + ")");
            send(Json.object("jsonrpc", "2.0", "id", id, "result", result));
        } catch (RpcException e) {
            sendError(id, e.code(), e.getMessage());
        } catch (RuntimeException e) {
            log.error("request " + method + " failed", e);
            sendError(id, ErrorCodes.INTERNAL_ERROR, "Internal error in " + method + ": " + e);
        }
    }

    private void notification(String method, JsonObject params) {
        log.trace("<- " + method);
        NotificationHandler handler = notifications.get(method);
        if (handler == null) {
            return;   // unknown notifications (including $/ ones) are ignored, as the protocol says
        }
        try {
            handler.handle(params);
        } catch (RuntimeException e) {
            log.error("notification " + method + " failed", e);
        }
    }

    private void sendError(Object id, int code, String message) {
        log.trace("-> error (id " + id + "): " + message);
        send(Json.object("jsonrpc", "2.0", "id", id, "error", Json.object("code", code, "message", message)));
    }

    private void send(Object message) {
        try {
            writer.write(Json.write(message));
        } catch (IOException e) {
            log.error("cannot write a message", e);
            stopped = true;
        }
    }
}
