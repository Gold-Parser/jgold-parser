package com.goldparser.lsp.transport;

import java.io.Closeable;
import java.io.InputStream;
import java.io.OutputStream;

/** A way to exchange bytes with one client. */
public interface Connection extends Closeable {
    /** @return what the client sends */
    InputStream in();

    /** @return where answers go */
    OutputStream out();
}
