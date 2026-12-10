# MIN Chat

## TLS transport encryption

The client and server require TLS for every connection. Credentials, chat messages, and profile data are encrypted in transit. The client verifies the server certificate and its hostname; plaintext connections and untrusted certificates are rejected. The server still sees messages while processing them, so this is not end-to-end encryption.

The server requires a PKCS12 keystore containing its certificate and private key. Set `SERVER_TLS_KEYSTORE` and `SERVER_TLS_KEYSTORE_PASSWORD` when starting the server. For a CA-issued certificate, the client can use the JVM's standard trusted certificate authorities. For a self-signed certificate, give the client a truststore containing the server certificate with `CLIENT_TLS_TRUSTSTORE` and, if applicable, `CLIENT_TLS_TRUSTSTORE_PASSWORD`.

For local development on Windows, create a self-signed certificate and truststore (replace the example password with a private value):

```powershell
New-Item -ItemType Directory -Force .\certs
keytool -genkeypair -alias min-chat -keyalg RSA -keysize 3072 -validity 365 -dname "CN=localhost" -ext "SAN=dns:localhost,ip:127.0.0.1" -storetype PKCS12 -keystore .\certs\server.p12 -storepass "replace-this-password" -keypass "replace-this-password" -noprompt
keytool -exportcert -rfc -alias min-chat -keystore .\certs\server.p12 -storepass "replace-this-password" -file .\certs\server.crt
keytool -importcert -noprompt -alias min-chat-server -file .\certs\server.crt -storetype PKCS12 -keystore .\certs\client-truststore.p12 -storepass "replace-this-password"
$env:SERVER_TLS_KEYSTORE = (Resolve-Path .\certs\server.p12).Path
$env:SERVER_TLS_KEYSTORE_PASSWORD = "replace-this-password"
$env:CLIENT_TLS_TRUSTSTORE = (Resolve-Path .\certs\client-truststore.p12).Path
$env:CLIENT_TLS_TRUSTSTORE_PASSWORD = "replace-this-password"
```

Run the server and client from that environment. Set `CLIENT_SERVER_HOST` to a hostname or IP address present in the certificate's Subject Alternative Name; for the example above, use `localhost` or `127.0.0.1`.

For Docker Compose, place the server keystore at `certs/server.p12` and set `SERVER_TLS_KEYSTORE_PASSWORD` in the environment used by Compose. The Compose service mounts the keystore read-only. Configure the client truststore as above and connect to the certificate's hostname on port `60000`. Do not commit the `certs` directory or production private keys. Use a secret manager rather than a checked-in environment file for production credentials.