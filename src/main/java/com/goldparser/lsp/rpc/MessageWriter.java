package com.goldparser.lsp.rpc;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Writes {@code Content-Length}-framed messages; safe to call from several threads. */
public final class MessageWriter {
    private final OutputStream out;

    /** @param out the stream to write to */
    public MessageWriter(OutputStream out) {
        this.out = out;
    }

    /**
     * @param json one message body
     * @throws IOException if the stream fails
     */
    public synchronized void write(String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        out.write(("Content-Length: " + body.length + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        out.write(body);
        out.flush();
    }
}
