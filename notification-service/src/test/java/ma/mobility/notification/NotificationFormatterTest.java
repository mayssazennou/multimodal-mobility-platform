package ma.mobility.notification;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationFormatterTest {

    @Test
    void confirmedEventSaysTheTripIsConfirmed() {
        String line = NotificationFormatter.describe("saga-1", "{\"type\":\"BookingConfirmed\",\"sagaId\":\"saga-1\"}");
        assertTrue(line.contains("[BookingConfirmed]"));
        assertTrue(line.contains("saga=saga-1"));
        assertTrue(line.contains("confirmé"));
    }

    @Test
    void failedAndCancelledEventsSayItWasCancelled() {
        assertTrue(NotificationFormatter.describe("s", "{\"type\":\"SagaFailed\"}").contains("annulée"));
        assertTrue(NotificationFormatter.describe("s", "{\"eventType\":\"BookingCancelled\"}").contains("annulée"));
    }

    @Test
    void holdEventIsRecognised() {
        assertTrue(NotificationFormatter.describe("s", "{\"type\":\"HoldCreated\"}").contains("maintenues"));
    }

    @Test
    void unreadablePayloadDoesNotBreakTheConsumer() {
        String line = NotificationFormatter.describe(null, "pas du json");
        assertTrue(line.contains("[INCONNU]"));
        assertTrue(NotificationFormatter.describe("s", null).contains("[INCONNU]"));
    }
}
