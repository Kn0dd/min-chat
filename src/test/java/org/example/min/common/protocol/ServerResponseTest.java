package org.example.min.common.protocol;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerResponseTest {
    @Test
    void preservesAdministratorFlagAcrossJsonRoundTrip() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        ServerResponse authenticationResponse = new ServerResponse(MessageType.AUTH_RESULT, true, "New Admin",
                "Login successful", 1, null, null, true);

        ServerResponse restored = objectMapper.readValue(objectMapper.writeValueAsString(authenticationResponse),
                ServerResponse.class);

        assertTrue(restored.administrator());
    }
}