package ma.mobility.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

/**
 * Réservation multimodale : la gateway transmet la demande au saga-service, qui orchestre
 * hold -> confirm (et la compensation en cas d'échec). La réponse de la saga est renvoyée telle quelle.
 * Le client n'a jamais accès aux opérations internes (hold, confirm, cancel) : seule la saga les appelle.
 */
@RestController
@RequestMapping("/api/v1/bookings")
class BookingController {

    private final RestClient saga;

    BookingController(@Value("${saga.url}") String sagaUrl,
                      @Value("${saga.timeout-seconds}") long timeoutSeconds) {
        HttpClient http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));   // la saga fait 6 appels : délai plus long
        this.saga = RestClient.builder().baseUrl(sagaUrl).requestFactory(factory).build();
    }

    @PostMapping
    ResponseEntity<String> book(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                @RequestBody String body) {
        return saga.post().uri("/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", idempotencyKey)
                .body(body)
                .exchange((request, response) -> passThrough(response));
    }

    @GetMapping("/{id}")
    ResponseEntity<String> get(@PathVariable UUID id) {
        return saga.get().uri("/bookings/{id}", id)
                .exchange((request, response) -> passThrough(response));
    }

    /** Renvoie code, type et corps de la saga sans les modifier (y compris 404 ou 409). */
    private static ResponseEntity<String> passThrough(ClientHttpResponse response) throws IOException {
        HttpHeaders headers = new HttpHeaders();
        MediaType contentType = response.getHeaders().getContentType();
        if (contentType != null) headers.setContentType(contentType);
        String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
        return new ResponseEntity<>(body, headers, response.getStatusCode());
    }
}
