package com.goldparser.lsp.transport;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Standard input and output: what editors use when they start the server as a child process. */
public final class StdioTransport implements Transport {
    private final InputStream in;
    private final OutputStream out;

    /**
     * @param in  the client's messages
     * @param out the server's messages; nothing else may be written there
     */
    public StdioTransport(InputStream in, OutputStream out) {
        this.in = new BufferedInputStream(in);
        this.out = out;
    }

    @Override
    public Connection open() {
        return new Connection() {
            @Override
            public InputStream in() {
                return in;
            }

            @Override
            public OutputStream out() {
                return out;
            }

            @Override
            public void close() {
                // standard streams stay open
            }
        };
    }
}
