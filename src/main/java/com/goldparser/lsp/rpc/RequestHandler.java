package com.goldparser.lsp.rpc;

import com.goldparser.lsp.json.JsonObject;

/** Answers one kind of request. */
@FunctionalInterface
public interface RequestHandler {
    /**
     * @param params the request's {@code params} (empty when absent)
     * @return the result: a JSON value in plain Java form, or {@code null}
     * @throws RpcException to answer with an error
     */
    Object handle(JsonObject params);
}
