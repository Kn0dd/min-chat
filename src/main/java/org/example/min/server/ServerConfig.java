package org.example.min.server;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Properties;

public record ServerConfig(int port, Path databasePath, Path tlsKeyStorePath, String tlsKeyStorePassword) {
    private static final String CONFIG_RESOURCE = "/application.properties";

    public static ServerConfig load() throws IOException {
        Properties properties = new Properties();
        try (InputStream input = ServerConfig.class.getResourceAsStream(CONFIG_RESOURCE)) {
            if (input == null) {
                throw new IOException("Missing configuration resource: " + CONFIG_RESOURCE);
            }
            properties.load(input);
        }

        int port;
        try {
            String configuredPort = configuredValue(properties, "server.port", "SERVER_PORT", "5050");
            port = Integer.parseInt(configuredPort.trim());
        } catch (NumberFormatException exception) {
            throw new IOException("Invalid server.port in application.properties", exception);
        }
        if (port < 1 || port > 65535) {
            throw new IOException("server.port must be between 1 and 65535");
        }

        String databasePath = configuredValue(properties, "server.database.path", "SERVER_DATABASE_PATH",
                "data/chat.db").trim();
        if (databasePath.isEmpty()) {
            throw new IOException("server.database.path must not be empty");
        }

        String keyStorePath = configuredValue(properties, "server.tls.key-store", "SERVER_TLS_KEYSTORE", "").trim();
        if (keyStorePath.isEmpty()) {
            throw new IOException("SERVER_TLS_KEYSTORE must point to a PKCS12 TLS keystore");
        }
        String keyStorePassword = configuredValue(properties, "server.tls.key-store-password",
                "SERVER_TLS_KEYSTORE_PASSWORD", "");
        if (keyStorePassword.isEmpty()) {
            throw new IOException("SERVER_TLS_KEYSTORE_PASSWORD must be set");
        }
        return new ServerConfig(port, Path.of(databasePath), Path.of(keyStorePath), keyStorePassword);
    }

    private static String configuredValue(Properties properties, String propertyName, String environmentName,
                                          String defaultValue) {
        String environmentValue = System.getenv(environmentName);
        if (environmentValue != null) {
            return environmentValue;
        }
        return System.getProperty(propertyName, properties.getProperty(propertyName, defaultValue));
    }
}