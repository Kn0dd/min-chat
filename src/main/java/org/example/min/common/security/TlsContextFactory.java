package org.example.min.common.security;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.Key;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.Set;

public final class TlsContextFactory {
    private static final String[] PREFERRED_PROTOCOLS = {"TLSv1.3", "TLSv1.2"};

    private TlsContextFactory() {
    }

    public static SSLContext createServerContext(Path keyStorePath, char[] keyStorePassword) throws IOException {
        if (keyStorePath == null || keyStorePassword == null || keyStorePassword.length == 0) {
            throw new IOException("A TLS keystore path and password are required");
        }

        try {
            KeyStore keyStore = loadKeyStore(keyStorePath, keyStorePassword);
            if (!containsPrivateKey(keyStore, keyStorePassword)) {
                throw new IOException("The TLS keystore must contain a private key");
            }
            KeyManagerFactory keyManagerFactory = KeyManagerFactory.getInstance(
                    KeyManagerFactory.getDefaultAlgorithm());
            keyManagerFactory.init(keyStore, keyStorePassword);

            SSLContext context = SSLContext.getInstance("TLS");
            context.init(keyManagerFactory.getKeyManagers(), null, new SecureRandom());
            return context;
        } catch (GeneralSecurityException exception) {
            throw new IOException("Could not initialize the TLS server context", exception);
        }
    }

    public static SSLContext createClientContext(Path trustStorePath, char[] trustStorePassword) throws IOException {
        if (trustStorePath == null) {
            if (trustStorePassword != null && trustStorePassword.length > 0) {
                throw new IOException("A TLS truststore password requires a truststore path");
            }
            try {
                return SSLContext.getDefault();
            } catch (GeneralSecurityException exception) {
                throw new IOException("Could not initialize the default TLS client context", exception);
            }
        }

        try {
            KeyStore trustStore = loadKeyStore(trustStorePath, trustStorePassword);
            TrustManagerFactory trustManagerFactory = TrustManagerFactory.getInstance(
                    TrustManagerFactory.getDefaultAlgorithm());
            trustManagerFactory.init(trustStore);

            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, trustManagerFactory.getTrustManagers(), new SecureRandom());
            return context;
        } catch (GeneralSecurityException exception) {
            throw new IOException("Could not initialize the TLS client context", exception);
        }
    }

    public static void configureServerSocket(SSLServerSocket socket) throws IOException {
        SSLParameters parameters = socket.getSSLParameters();
        parameters.setProtocols(enabledProtocols(socket.getSupportedProtocols()));
        socket.setSSLParameters(parameters);
    }

    public static void configureClientSocket(SSLSocket socket) throws IOException {
        SSLParameters parameters = socket.getSSLParameters();
        parameters.setProtocols(enabledProtocols(socket.getSupportedProtocols()));
        parameters.setEndpointIdentificationAlgorithm("HTTPS");
        socket.setSSLParameters(parameters);
    }

    private static KeyStore loadKeyStore(Path path, char[] password) throws IOException, GeneralSecurityException {
        try (InputStream input = Files.newInputStream(path)) {
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            keyStore.load(input, password);
            return keyStore;
        } catch (IOException exception) {
            throw new IOException("Could not load TLS keystore: " + path, exception);
        }
    }

    private static boolean containsPrivateKey(KeyStore keyStore, char[] password) throws GeneralSecurityException {
        Enumeration<String> aliases = keyStore.aliases();
        while (aliases.hasMoreElements()) {
            String alias = aliases.nextElement();
            Key key = keyStore.getKey(alias, password);
            if (key instanceof PrivateKey && keyStore.getCertificate(alias) != null) {
                return true;
            }
        }
        return false;
    }

    private static String[] enabledProtocols(String[] supportedProtocols) throws IOException {
        Set<String> supported = Set.of(supportedProtocols);
        String[] enabled = Arrays.stream(PREFERRED_PROTOCOLS)
                .filter(supported::contains)
                .toArray(String[]::new);
        if (enabled.length == 0) {
            throw new IOException("This Java runtime does not support TLS 1.2 or TLS 1.3");
        }
        return enabled;
    }
}