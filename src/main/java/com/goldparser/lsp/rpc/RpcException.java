package com.goldparser.lsp.rpc;

/** A request that fails with a JSON-RPC error response. */
public final class RpcException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final int code;

    /**
     * @param code    a code from {@link ErrorCodes}
     * @param message what is wrong
     */
    public RpcException(int code, String message) {
        super(message);
        this.code = code;
    }

    /** @return the JSON-RPC error code */
    public int code() {
        return code;
    }
}
