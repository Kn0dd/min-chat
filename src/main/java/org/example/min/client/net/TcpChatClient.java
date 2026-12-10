package org.example.min.client.net;

import org.example.min.common.protocol.ClientRequest;
import org.example.min.common.protocol.ErrorCode;
import org.example.min.common.protocol.ServerResponse;
import org.example.min.common.security.TlsContextFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;

public final class TcpChatClient {
    private static final Logger LOGGER = LoggerFactory.getLogger(TcpChatClient.class);
    private static final int CONNECT_TIMEOUT_MILLIS = 5000;

    private final String host;
    private final int port;
    private final SSLContext tlsContext;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ExecutorService readerExecutor = Executors.newSingleThreadExecutor();
    private Socket socket;
    private volatile BufferedReader reader;
    private BufferedWriter writer;
    private volatile Consumer<ServerResponse> responseHandler;
    private volatile boolean closed;

    public TcpChatClient(String host, int port, SSLContext tlsContext) {
        this.host = host;
        this.port = port;
        this.tlsContext = tlsContext;
    }

    public synchronized void connect() throws IOException {
        if (closed) {
            throw new ConnectionException("Client is closed");
        }
        if (socket != null && socket.isConnected() && !socket.isClosed()) {
            return;
        }

        Socket transport = new Socket();
        SSLSocket connection = null;
        try {
            transport.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MILLIS);
            connection = (SSLSocket) tlsContext.getSocketFactory().createSocket(transport, host, port, true);
            TlsContextFactory.configureClientSocket(connection);
            connection.setSoTimeout(CONNECT_TIMEOUT_MILLIS);
            connection.startHandshake();
            connection.setSoTimeout(0);
            socket = connection;
            reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8));
            writer = new BufferedWriter(new OutputStreamWriter(connection.getOutputStream(), StandardCharsets.UTF_8));
            readerExecutor.submit(this::readResponses);
        } catch (IOException exception) {
            try {
                if (connection != null) {
                    connection.close();
                } else {
                    transport.close();
                }
            } catch (IOException ignored) {
                // The connection could not be established.
            }
            closeConnection();
            throw new ConnectionException("Could not connect to chat server", exception);
        }
    }

    public synchronized void send(ClientRequest request) throws IOException {
        if (socket == null || socket.isClosed() || writer == null) {
            throw new ConnectionException("Client is not connected");
        }
        try {
            writer.write(objectMapper.writeValueAsString(request));
            writer.newLine();
            writer.flush();
        } catch (IOException exception) {
            throw new ConnectionException("Could not send request to chat server", exception);
        }
    }

    public synchronized void setResponseHandler(Consumer<ServerResponse> responseHandler) {
        this.responseHandler = responseHandler;
    }

    private void readResponses() {
        try {
            String line;
            while (!closed && (line = reader.readLine()) != null) {
                ServerResponse response = objectMapper.readValue(line, ServerResponse.class);
                Consumer<ServerResponse> handler = responseHandler;
                if (handler != null) {
                    handler.accept(response);
                }
            }
            if (!closed) {
                notifyConnectionClosed();
            }
        } catch (IOException | JacksonException exception) {
            if (!closed) {
                LOGGER.error("Connection with chat server failed", exception);
                notifyConnectionClosed();
            }
        } finally {
            closeConnection();
        }
    }

    private void notifyConnectionClosed() {
        Consumer<ServerResponse> handler = responseHandler;
        if (handler != null) {
            handler.accept(ServerResponse.error(ErrorCode.SERVER_ERROR, "Connection to server was closed"));
        }
    }

    private synchronized void closeConnection() {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // The socket is already closed.
            }
            socket = null;
        }
        reader = null;
        writer = null;
    }

    public synchronized void close() {
        closed = true;
        closeConnection();
        readerExecutor.shutdownNow();
    }
}