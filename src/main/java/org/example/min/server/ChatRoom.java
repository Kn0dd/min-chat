package org.example.min.server;

import org.example.min.common.protocol.ServerResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class ChatRoom {
    private static final Logger LOGGER = LoggerFactory.getLogger(ChatRoom.class);
    private final Set<ClientConnection> participants = new HashSet<>();

    synchronized int join(ClientConnection participant) {
        if (participants.add(participant)) {
            broadcastUserCount(participant);
        }
        return participants.size();
    }

    synchronized void leave(ClientConnection participant) {
        if (participants.remove(participant)) {
            broadcastUserCount(null);
        }
    }

    synchronized void broadcastMessage(String username, String content) {
        ServerResponse response = ServerResponse.chatMessage(username, content);
        for (ClientConnection participant : List.copyOf(participants)) {
            sendOrDisconnect(participant, response);
        }
    }

    synchronized void closeAll() {
        for (ClientConnection participant : List.copyOf(participants)) {
            participant.closeConnection();
        }
        participants.clear();
    }

    private void broadcastUserCount(ClientConnection excludedParticipant) {
        ServerResponse response = ServerResponse.userCount(participants.size());
        for (ClientConnection participant : List.copyOf(participants)) {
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