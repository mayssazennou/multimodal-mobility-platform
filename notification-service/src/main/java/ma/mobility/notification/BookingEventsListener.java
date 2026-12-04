package ma.mobility.notification;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Chorégraphie : le service réagit seul aux événements publiés par la saga, sans jamais la bloquer.
 * La "notification" est une ligne de journal (suffisant pour ce projet) ; en vrai, ce serait un e-mail ou un SMS.
 * Les événements sont lus au moins une fois : recevoir deux fois le même événement ne fait que répéter une ligne de log.
 */
@Component
class BookingEventsListener {

    private static final Logger log = LoggerFactory.getLogger(BookingEventsListener.class);

    @KafkaListener(topics = "${notifications.topic}")
    void onEvent(ConsumerRecord<String, String> record) {
        log.info(NotificationFormatter.describe(record.key(), record.value()));
    }
}
