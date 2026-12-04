package ma.mobility.gateway;

import ma.mobility.canonical.Mode;
import ma.mobility.canonical.Offer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/** Valide les offres auprès des opérateurs, puis transmet leurs tarifs officiels au pricing-service. */
@RestController
@RequestMapping("/api/v1/quotes")
class QuoteController {

    record SelectedOffer(String offerId, String origin, String destination, String date, int quantity) { }
    record QuoteRequest(List<SelectedOffer> items) { }
    record PricingItem(Mode mode, long amountMinor, int quantity) { }
    record PricingRequest(List<PricingItem> items) { }

    private final OperatorClient operators;
    private final RestClient pricing;

    QuoteController(OperatorClient operators,
                    @Value("${pricing.url}") String pricingUrl,
                    @Value("${pricing.timeout-seconds}") long timeoutSeconds) {
        this.operators = operators;
        HttpClient http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        this.pricing = RestClient.builder().baseUrl(pricingUrl).requestFactory(factory).build();
    }

    @PostMapping
    ResponseEntity<String> quote(@RequestBody QuoteRequest request) {
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw new InvalidQuoteRequestException("au moins une offre est requise");
        }

        List<PricingItem> pricedItems = new ArrayList<>();
        for (SelectedOffer item : request.items()) {
            Mode mode = validate(item);
            List<Offer> offers;
            try {
                offers = operators.search(mode, item.origin(), item.destination(), item.date());
            } catch (RuntimeException e) {
                throw new QuoteUnavailableException("impossible de vérifier l'offre auprès de " + mode, e);
            }

            Offer selected = offers.stream()
                    .filter(offer -> offer.offerId().equals(item.offerId()))
                    .findFirst()
                    .orElseThrow(() -> new InvalidQuoteRequestException("offre absente ou expirée : " + item.offerId()));
            if (item.quantity() > selected.seatsAvailable()) {
                throw new InvalidQuoteRequestException("quantité supérieure aux disponibilités : " + item.offerId());
            }
            pricedItems.add(new PricingItem(mode, selected.price().amountMinor(), item.quantity()));
        }

        try {
            return pricing.post().uri("/v1/quotes")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new PricingRequest(pricedItems))
                    .exchange((requestMessage, response) -> passThrough(response));
        } catch (ResourceAccessException e) {
            throw new QuoteUnavailableException("pricing-service indisponible", e);
        }
    }

    private static Mode validate(SelectedOffer item) {
        if (item == null || blank(item.offerId()) || blank(item.origin()) || blank(item.destination()) || blank(item.date())) {
            throw new InvalidQuoteRequestException("offerId, origin, destination et date sont requis");
        }
        if (item.quantity() < 1) throw new InvalidQuoteRequestException("quantity doit être >= 1");
        int separator = item.offerId().indexOf(':');
        if (separator < 1 || separator == item.offerId().length() - 1) {
            throw new InvalidQuoteRequestException("format d'offre invalide");
        }
        try {
            LocalDate.parse(item.date());
            return Mode.valueOf(item.offerId().substring(0, separator));
        } catch (DateTimeParseException | IllegalArgumentException e) {
            throw new InvalidQuoteRequestException("date ou mode invalide", e);
        }
    }

    private static boolean blank(String value) { return value == null || value.isBlank(); }

    private static ResponseEntity<String> passThrough(ClientHttpResponse response) throws IOException {
        HttpHeaders headers = new HttpHeaders();
        MediaType contentType = response.getHeaders().getContentType();
        if (contentType != null) headers.setContentType(contentType);
        String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
        return new ResponseEntity<>(body, headers, response.getStatusCode());
    }
}

class InvalidQuoteRequestException extends RuntimeException {
    InvalidQuoteRequestException(String message) { super(message); }
    InvalidQuoteRequestException(String message, Throwable cause) { super(message, cause); }
}

class QuoteUnavailableException extends RuntimeException {
    QuoteUnavailableException(String message, Throwable cause) { super(message, cause); }
}
