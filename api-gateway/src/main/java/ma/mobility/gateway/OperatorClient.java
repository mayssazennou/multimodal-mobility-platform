package ma.mobility.gateway;

import ma.mobility.canonical.Mode;
import ma.mobility.canonical.Offer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Appelle les trois opérateurs avec le même contrat REST. La gateway ne sait pas ce qu il y a derrière
 * (CORBA, SOAP ou REST natif) : c est le rôle des bridges.
 * C est ici que Resilience4j (circuit breaker) viendra se brancher.
 */
@Component
class OperatorClient {

    private final Map<Mode, RestClient> clients = new EnumMap<>(Mode.class);

    OperatorClient(@Value("${operators.rail.url}") String railUrl,
                   @Value("${operators.air.url}") String airUrl,
                   @Value("${operators.car.url}") String carUrl,
                   @Value("${operators.timeout-seconds}") long timeoutSeconds) {
        clients.put(Mode.RAIL, client(railUrl, timeoutSeconds));
        clients.put(Mode.AIR, client(airUrl, timeoutSeconds));
        clients.put(Mode.CAR, client(carUrl, timeoutSeconds));
    }

    private static RestClient client(String baseUrl, long timeoutSeconds) {
        Duration timeout = Duration.ofSeconds(timeoutSeconds);
        // HTTP/1.1 forcé : évite les tentatives de montée en HTTP/2 sur du HTTP simple
        HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(timeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(timeout);
        return RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    List<Offer> search(Mode mode, String origin, String destination, String date) {
        Offer[] offers = clients.get(mode).get()
                .uri("/offers?origin={o}&destination={d}&date={t}", origin, destination, date)
                .retrieve()
                .body(Offer[].class);
        return offers == null ? List.of() : List.of(offers);
    }
}
