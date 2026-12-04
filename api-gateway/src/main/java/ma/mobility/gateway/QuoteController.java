package ma.mobility.gateway;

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
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** Devis d'un voyage multimodal : la gateway transmet au pricing-service et relaie sa réponse telle quelle. */
@RestController
@RequestMapping("/api/v1/quotes")
class QuoteController {

    private final RestClient pricing;

    QuoteController(@Value("${pricing.url}") String pricingUrl,
                    @Value("${pricing.timeout-seconds}") long timeoutSeconds) {
        HttpClient http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        this.pricing = RestClient.builder().baseUrl(pricingUrl).requestFactory(factory).build();
    }

    @PostMapping
    ResponseEntity<String> quote(@RequestBody String body) {
        return pricing.post().uri("/v1/quotes")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange((request, response) -> passThrough(response));
    }

    private static ResponseEntity<String> passThrough(ClientHttpResponse response) throws IOException {
        HttpHeaders headers = new HttpHeaders();
        MediaType contentType = response.getHeaders().getContentType();
        if (contentType != null) headers.setContentType(contentType);
        String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
        return new ResponseEntity<>(body, headers, response.getStatusCode());
    }
}
