package com.goldparser.lsp.rpc;

import com.goldparser.lsp.json.JsonObject;

/** Takes one kind of notification (no answer is sent). */
@FunctionalInterface
public interface NotificationHandler {
    /** @param params the notification's {@code params} (empty when absent) */
    void handle(JsonObject params);
}
