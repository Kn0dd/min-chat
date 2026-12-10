# MIN Chat

## Network connection

The client and server communicate over plain TCP without transport encryption. Login credentials, chat messages, and profile data are sent as readable text and can be intercepted by anyone able to observe the network traffic. Use this only on a trusted network; do not expose the server directly to the public internet.

The server listens on port `5050` by default. Set `CLIENT_SERVER_HOST` and `CLIENT_SERVER_PORT` for the client when connecting to another host or port. Docker Compose publishes the server on port `60000` on the host and forwards it to port `5050` in the container; no certificates or TLS environment variables are required.

Start the server with Docker Compose:

```sh
docker compose up -d --build
docker compose logs -f server
```

For remote access, protect the connection outside the application (for example, with a VPN) rather than sending credentials over an untrusted network.