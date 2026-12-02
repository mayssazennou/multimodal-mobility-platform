package ma.mobility.gateway;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import ma.mobility.canonical.Mode;
import ma.mobility.canonical.Offer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Appelle les trois opérateurs avec le même contrat REST. La gateway ne sait pas ce qu'il y a derrière
 * (CORBA, SOAP ou REST natif) : c'est le rôle des bridges.
 *
 * Un circuit breaker par opérateur : après plusieurs pannes de suite, on arrête de l'appeler un moment
 * (réponse immédiate "indisponible") au lieu d'attendre le délai maximum à chaque recherche.
 */
@Component
class OperatorClient {

    private static final Logger log = LoggerFactory.getLogger(OperatorClient.class);

    private final Map<Mode, RestClient> clients = new EnumMap<>(Mode.class);
    private final Map<Mode, CircuitBreaker> breakers = new EnumMap<>(Mode.class);

    OperatorClient(@Value("${operators.rail.url}") String railUrl,
                   @Value("${operators.air.url}") String airUrl,
                   @Value("${operators.car.url}") String carUrl,
                   @Value("${operators.timeout-seconds}") long timeoutSeconds,
                   @Value("${operators.breaker.min-calls}") int minCalls,
                   @Value("${operators.breaker.open-seconds}") long openSeconds) {
        clients.put(Mode.RAIL, client(railUrl, timeoutSeconds));
        clients.put(Mode.AIR, client(airUrl, timeoutSeconds));
        clients.put(Mode.CAR, client(carUrl, timeoutSeconds));

        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowSize(minCalls * 2)           // on regarde les derniers appels
                .minimumNumberOfCalls(minCalls)            // pas d'ouverture avant ce nombre d'appels
                .failureRateThreshold(50)                  // ouvre si la moitié des appels échouent
                .waitDurationInOpenState(Duration.ofSeconds(openSeconds))
                .recordException(OperatorClient::operatorIsDown)
                .build();
        CircuitBreakerRegistry registry = CircuitBreakerRegistry.of(config);
        for (Mode mode : clients.keySet()) {
            CircuitBreaker breaker = registry.circuitBreaker(mode.name());
            breaker.getEventPublisher().onStateTransition(e ->
                    log.warn("Circuit breaker {} : {}", mode, e.getStateTransition()));
            breakers.put(mode, breaker);
        }
    }

    /**
     * Seuls comptent comme pannes : l'opérateur injoignable ou trop lent, et le 503 du contrat.
     * Un refus métier (409) ou une requête invalide (400) ne comptent PAS : l'opérateur fonctionne.
     */
    static boolean operatorIsDown(Throwable t) {
        return t instanceof ResourceAccessException
                || (t instanceof HttpServerErrorException e && e.getStatusCode().value() == 503);
    }

    List<Offer> search(Mode mode, String origin, String destination, String date) {
        return breakers.get(mode).executeSupplier(() -> {
            Offer[] offers = clients.get(mode).get()
                    .uri("/offers?origin={o}&destination={d}&date={t}", origin, destination, date)
                    .retrieve()
                    .body(Offer[].class);
            return offers == null ? List.of() : List.of(offers);
        });
    }

    private static RestClient client(String baseUrl, long timeoutSeconds) {
        Duration timeout = Duration.ofSeconds(timeoutSeconds);
        // HTTP/1.1 forcé : évite les tentatives de montée en HTTP/2 sur du HTTP simple
        HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(timeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(timeout);
        return RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }
}
