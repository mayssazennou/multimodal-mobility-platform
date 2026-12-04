package ma.mobility.saga_service.notification;

import ma.mobility.saga_service.entities.SagaEntity;
import ma.mobility.saga_service.domain.SagaState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;

/** Publie un événement de notification quand la réservation atteint un état final. */
@Component
public class BookingNotificationPublisher {

    private static final Logger log = LoggerFactory.getLogger(BookingNotificationPublisher.class);

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final String topic;

    public BookingNotificationPublisher(KafkaTemplate<String, String> kafka,
                                        ObjectMapper json,
                                        @Value("${notifications.topic}") String topic) {
        this.kafka = kafka;
        this.json = json;
        this.topic = topic;
    }

    public void publish(SagaEntity saga) {
        String type = switch (saga.getState()) {
            case CONFIRMED -> "BOOKING_COMPLETED";
            case COMPENSATED -> "BOOKING_CANCELLED";
            case FAILED_MANUAL -> "BOOKING_FAILED_MANUAL";
            default -> throw new IllegalArgumentException("la saga n'est pas dans un état final : " + saga.getState());
        };
        String payload;
        try {
            payload = json.writeValueAsString(new NotificationEvent(
                    type, saga.getId().toString(), saga.getState().name(), saga.getFailureReason(), Instant.now()));
        } catch (JacksonException e) {
            log.error("Impossible de sérialiser la notification pour la saga {}", saga.getId(), e);
            return;
        }

        kafka.send(topic, saga.getId().toString(), payload).whenComplete((result, error) -> {
            if (error != null) log.error("Échec de publication de la notification pour la saga {}", saga.getId(), error);
            else log.info("Notification {} publiée pour la saga {}", type, saga.getId());
        });
    }

    private record NotificationEvent(String eventType, String sagaId, String state, String reason, Instant occurredAt) { }
}
