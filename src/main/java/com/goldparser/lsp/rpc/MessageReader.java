package com.goldparser.lsp.rpc;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/** Reads {@code Content-Length}-framed messages (the LSP base protocol) from a stream. */
public final class MessageReader {
    private final InputStream in;

    /** @param in the stream to read; used unbuffered, so wrap it in a buffered stream for speed */
    public MessageReader(InputStream in) {
        this.in = in;
    }

    /**
     * @return the next message body, or empty at the end of the stream
     * @throws IOException if the stream fails or a frame is malformed
     */
    public Optional<String> read() throws IOException {
        int length = -1;
        while (true) {
            String line = readHeaderLine();
            if (line == null) {
                return Optional.empty();
            }
            if (line.isEmpty()) {
                break;
            }
            int colon = line.indexOf(':');
            if (colon > 0 && line.substring(0, colon).trim().equalsIgnoreCase("Content-Length")) {
                try {
                    length = Integer.parseInt(line.substring(colon + 1).trim());
                } catch (NumberFormatException e) {
                    throw new IOException("Bad Content-Length header: " + line);
                }
            }
        }
        if (length < 0) {
            throw new IOException("Message without a Content-Length header");
        }
        byte[] body = in.readNBytes(length);
        if (body.length < length) {
            throw new IOException("The stream ended inside a message");
        }
        return Optional.of(new String(body, StandardCharsets.UTF_8));
    }

    /** @return a header line without its line break, or {@code null} at the end of the stream */
    private String readHeaderLine() throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) >= 0) {
            if (b == '\n') {
                String s = line.toString(StandardCharsets.UTF_8);
                return s.endsWith("\r") ? s.substring(0, s.length() - 1) : s;
            }
            line.write(b);
        }
        return line.size() == 0 ? null : line.toString(StandardCharsets.UTF_8);
    }
}
