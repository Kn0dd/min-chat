package org.example.min.client.net;

import org.example.min.common.protocol.ClientRequest;
import org.example.min.common.protocol.ErrorCode;
import org.example.min.common.protocol.MessageType;
import org.example.min.common.protocol.ServerResponse;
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
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class TcpChatClient {
    private static final Logger LOGGER = LoggerFactory.getLogger(TcpChatClient.class);
    private static final int CONNECT_TIMEOUT_MILLIS = 5000;
    private static final long HEARTBEAT_INTERVAL_MILLIS = 5000;

    private final String host;
    private final int port;
    private final long heartbeatIntervalMillis;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ExecutorService readerExecutor = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService heartbeatExecutor = Executors.newSingleThreadScheduledExecutor();
    private Socket socket;
    private volatile BufferedReader reader;
    private BufferedWriter writer;
    private volatile Consumer<ServerResponse> responseHandler;
    private volatile boolean closed;
    private ScheduledFuture<?> heartbeatTask;

    public TcpChatClient(String host, int port) {
        this(host, port, HEARTBEAT_INTERVAL_MILLIS);
    }

    TcpChatClient(String host, int port, long heartbeatIntervalMillis) {
        if (heartbeatIntervalMillis < 1) {
            throw new IllegalArgumentException("Heartbeat interval must be positive");
        }
        this.host = host;
        this.port = port;
        this.heartbeatIntervalMillis = heartbeatIntervalMillis;
    }

    public synchronized void connect() throws IOException {
        if (closed) {
            throw new ConnectionException("Client is closed");
        }
        if (socket != null && socket.isConnected() && !socket.isClosed()) {
            return;
        }

        Socket connection = new Socket();
        try {
            connection.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MILLIS);
            socket = connection;
            reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8));
            writer = new BufferedWriter(new OutputStreamWriter(connection.getOutputStream(), StandardCharsets.UTF_8));
            heartbeatTask = heartbeatExecutor.scheduleAtFixedRate(this::sendHeartbeat, heartbeatIntervalMillis,
                    heartbeatIntervalMillis, TimeUnit.MILLISECONDS);
            readerExecutor.submit(this::readResponses);
        } catch (IOException exception) {
            try {
                connection.close();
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
            stopHeartbeat();
            closeConnection();
        }
    }

    private void sendHeartbeat() {
        try {
            send(new ClientRequest(MessageType.PING, null, null, null, null, null));
        } catch (IOException exception) {
            closeConnection();
        }
    }

    private synchronized void stopHeartbeat() {
        if (heartbeatTask != null) {
            heartbeatTask.cancel(false);
            heartbeatTask = null;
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
        stopHeartbeat();
        closeConnection();
        readerExecutor.shutdownNow();
        heartbeatExecutor.shutdownNow();
    }
}