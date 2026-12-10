package org.example.min.server;

import org.example.min.common.protocol.ErrorCode;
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
    private final Map<ClientConnection, Participant> participants = new LinkedHashMap<>();
    private final Set<String> onlineLogins = new HashSet<>();

    synchronized OptionalInt joinIfAbsent(ClientConnection participant, String login, String nickname, String avatar) {
        if (!onlineLogins.add(login)) {
            return OptionalInt.empty();
        }
        participants.put(participant, new Participant(login, nickname, avatar));
        broadcastUserCount(participant);
        return OptionalInt.of(participants.size());
    }

    synchronized void leave(ClientConnection participant) {
        Participant removed = participants.remove(participant);
        if (removed != null) {
            onlineLogins.remove(removed.login());
            broadcastUserCount(null);
        }
    }

    synchronized List<String> nicknames() {
        return participants.values().stream().map(Participant::nickname).toList();
    }

    synchronized boolean updateParticipantProfile(ClientConnection participant, String nickname, String avatar) {
        Participant current = participants.get(participant);
        if (current == null) {
            return false;
        }
        participants.put(participant, new Participant(current.login(), nickname, avatar));
        ServerResponse response = ServerResponse.accountUpdated(current.nickname(), nickname, avatar);
        for (ClientConnection connection : List.copyOf(participants.keySet())) {
            sendOrDisconnect(connection, response);
        }
        return true;
    }

    synchronized boolean disconnectByNickname(String nickname) {
        ClientConnection target = null;
        for (Map.Entry<ClientConnection, Participant> entry : participants.entrySet()) {
            if (entry.getValue().nickname().equalsIgnoreCase(nickname)) {
                target = entry.getKey();
                break;
            }
        }
        if (target == null) {
            return false;
        }

        Participant removed = participants.remove(target);
        onlineLogins.remove(removed.login());
        broadcastUserCount(null);
        try {
            target.send(ServerResponse.error(ErrorCode.NOT_AUTHENTICATED,
                    "You were disconnected by the administrator"));
        } catch (IOException exception) {
            LOGGER.error("Could not notify a disconnected user", exception);
        }
        target.closeConnection();
        return true;
    }

    synchronized void broadcastMessage(ClientConnection sender, String content) {
        Participant senderInfo = participants.get(sender);
        if (senderInfo == null) {
            return;
        }
        ServerResponse response = ServerResponse.chatMessage(senderInfo.nickname(), content, senderInfo.avatar());
        for (ClientConnection participant : List.copyOf(participants.keySet())) {
            sendOrDisconnect(participant, response);
        }
    }

    synchronized void closeAll() {
        for (ClientConnection participant : List.copyOf(participants.keySet())) {
            participant.closeConnection();
        }
        participants.clear();
        onlineLogins.clear();
    }

    private record Participant(String login, String nickname, String avatar) {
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
