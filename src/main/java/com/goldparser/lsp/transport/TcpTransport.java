package com.goldparser.lsp.transport;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.function.IntConsumer;

/** Listens on a TCP port and serves the first client that connects. */
public final class TcpTransport implements Transport {
    private final String host;
    private final int port;
    private final IntConsumer onListening;

    /**
     * @param host        address to listen on
     * @param port        port to listen on; {@code 0} picks a free one
     * @param onListening told the port actually bound, once the server is ready for a client
     */
    public TcpTransport(String host, int port, IntConsumer onListening) {
        this.host = host;
        this.port = port;
        this.onListening = onListening;
    }

    @Override
    public Connection open() throws IOException {
        ServerSocket server = new ServerSocket(port, 1, InetAddress.getByName(host));
        try {
            onListening.accept(server.getLocalPort());
            Socket client = server.accept();
            server.close();
            InputStream in = new BufferedInputStream(client.getInputStream());
            OutputStream out = client.getOutputStream();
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
                public void close() throws IOException {
                    client.close();
                }
            };
        } catch (IOException | RuntimeException e) {
            server.close();
            throw e;
        }
    }
}
