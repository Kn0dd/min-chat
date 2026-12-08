package org.example.min.server;

import org.example.min.common.protocol.ServerResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

final class ChatRoom {
    private static final Logger LOGGER = LoggerFactory.getLogger(ChatRoom.class);
    private final Map<ClientConnection, String> participants = new LinkedHashMap<>();
    private final Set<String> onlineUsernames = new HashSet<>();

    synchronized OptionalInt joinIfAbsent(ClientConnection participant, String username) {
        if (!onlineUsernames.add(username)) {
            return OptionalInt.empty();
        }
        participants.put(participant, username);
        broadcastUserCount(participant);
        return OptionalInt.of(participants.size());
    }

    synchronized void leave(ClientConnection participant) {
        String username = participants.remove(participant);
        if (username != null) {
            onlineUsernames.remove(username);
            broadcastUserCount(null);
        }
    }

    synchronized void broadcastMessage(String username, String content) {
        ServerResponse response = ServerResponse.chatMessage(username, content);
        for (ClientConnection participant : List.copyOf(participants.keySet())) {
            sendOrDisconnect(participant, response);
        }
    }

    synchronized void closeAll() {
        for (ClientConnection participant : List.copyOf(participants.keySet())) {
            participant.closeConnection();
        }
        participants.clear();
        onlineUsernames.clear();
    }

    private void broadcastUserCount(ClientConnection excludedParticipant) {
        ServerResponse response = ServerResponse.userCount(participants.size());
        for (ClientConnection participant : List.copyOf(participants.keySet())) {
            if (participant != excludedParticipant) {
                sendOrDisconnect(participant, response);
            }
        }
    }

    private static void sendOrDisconnect(ClientConnection participant, ServerResponse response) {
        try {
            participant.send(response);
        } catch (IOException exception) {
            LOGGER.error("Could not deliver a chat update", exception);
            participant.closeConnection();
        }
    }
}
