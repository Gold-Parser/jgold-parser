package com.goldparser.lsp.transport;

import java.io.IOException;

/** Where a language server meets its client. */
public interface Transport {
    /**
     * Waits until a client is there.
     *
     * @return the connection to it
     * @throws IOException if the transport cannot be set up
     */
    Connection open() throws IOException;
}
