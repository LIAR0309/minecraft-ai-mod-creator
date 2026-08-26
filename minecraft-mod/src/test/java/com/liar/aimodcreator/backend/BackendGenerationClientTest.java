package com.liar.aimodcreator.backend;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BackendGenerationClientTest {
    @Test
    void japaneseWorldNamesProduceStableSafeWorldIds() {
        String first = BackendGenerationClient.stableWorldId("カレーの世界");
        String again = BackendGenerationClient.stableWorldId("カレーの世界");
        String other = BackendGenerationClient.stableWorldId("別の世界");

        assertEquals(first, again);
        assertNotEquals(first, other);
        assertTrue(first.matches("[a-z][a-z0-9_]{1,47}"));
    }

    @Test
    void generationRequestPreservesJapaneseAndProtocolVersion() {
        JsonObject request = BackendGenerationClient.createGenerationRequest(
                "request-1",
                "食べると10秒間足が速くなるカレーを追加して",
                "world_0123456789abcdef"
        );

        assertEquals(1, request.get("protocol_version").getAsInt());
        assertEquals("request-1", request.get("request_id").getAsString());
        assertEquals(
                "食べると10秒間足が速くなるカレーを追加して",
                request.get("prompt").getAsString()
        );
    }

    @Test
    void webSocketEventsAreValidatedBeforeDispatch() {
        JsonObject event = BackendGenerationClient.parseGenerationEvent(
                "request-1",
                "{\"type\":\"progress\",\"request_id\":\"request-1\",\"message\":\"解析中\"}"
        );
        assertEquals("progress", event.get("type").getAsString());

        assertThrows(
                IllegalArgumentException.class,
                () -> BackendGenerationClient.parseGenerationEvent(
                        "request-1",
                        "{\"type\":\"progress\",\"request_id\":\"other\"}"
                )
        );
        assertThrows(
                IllegalArgumentException.class,
                () -> BackendGenerationClient.parseGenerationEvent(
                        "request-1",
                        "{\"type\":\"surprise\",\"request_id\":\"request-1\"}"
                )
        );
    }
}
