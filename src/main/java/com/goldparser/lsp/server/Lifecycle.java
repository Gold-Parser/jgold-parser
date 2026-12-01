package com.goldparser.lsp.server;

import com.goldparser.lsp.rpc.ErrorCodes;
import com.goldparser.lsp.rpc.NotificationHandler;
import com.goldparser.lsp.rpc.RequestHandler;
import com.goldparser.lsp.rpc.RpcException;

/** The protocol's life cycle: initialize, work, shutdown, exit. Wraps handlers so they only run while working. */
final class Lifecycle {
    private enum State { NEW, RUNNING, SHUTDOWN }

    private volatile State state = State.NEW;

    void initialized() {
        state = State.RUNNING;
    }

    void shutdown() {
        state = State.SHUTDOWN;
    }

    /** @return the process exit code the protocol asks for after {@code exit} */
    int exitCode() {
        return state == State.SHUTDOWN ? 0 : 1;
    }

    /** @return a handler that answers an error unless the server is initialized and not shut down */
    RequestHandler guardRequest(RequestHandler handler) {
        return params -> {
            if (state == State.NEW) {
                throw new RpcException(ErrorCodes.SERVER_NOT_INITIALIZED, "The server is not initialized");
            }
            if (state == State.SHUTDOWN) {
                throw new RpcException(ErrorCodes.INVALID_REQUEST, "The server is shut down");
            }
            return handler.handle(params);
        };
    }

    /** @return a handler that ignores the notification unless the server is initialized and not shut down */
    NotificationHandler guardNotification(NotificationHandler handler) {
        return params -> {
            if (state == State.RUNNING) {
                handler.handle(params);
            }
        };
    }
}
