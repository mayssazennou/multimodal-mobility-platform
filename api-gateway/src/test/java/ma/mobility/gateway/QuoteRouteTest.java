package ma.mobility.gateway;

import ma.mobility.canonical.Mode;
import ma.mobility.canonical.Money;
import ma.mobility.canonical.Offer;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Le pricing-service est simulé par un petit serveur HTTP. */
@SpringBootTest
@AutoConfigureMockMvc
class QuoteRouteTest {

    private static volatile String receivedBody;
    private static final HttpServer fakePricing = startFakePricing();

    private static HttpServer startFakePricing() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/v1/quotes", exchange -> {
                receivedBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                byte[] out = "{\"total\":{\"amountMinor\":8160,\"currency\":\"MAD\"}}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, out.length);
                exchange.getResponseBody().write(out);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void pricingUrl(DynamicPropertyRegistry registry) {
        registry.add("pricing.url", () -> "http://localhost:" + fakePricing.getAddress().getPort());
    }

    @Autowired MockMvc mvc;
    @org.springframework.test.context.bean.override.mockito.MockitoBean OperatorClient operators;

    private static final String BODY = "{\"items\":[{\"offerId\":\"RAIL:R1\",\"origin\":\"A\",\"destination\":\"B\",\"date\":\"2026-11-15\",\"quantity\":1}]}";

    @Test
    void forwardsTheQuoteRequestAndRelaysTheAnswer() throws Exception {
        LocalDateTime departure = LocalDateTime.of(2026, 11, 15, 9, 0);
        when(operators.search(eq(Mode.RAIL), eq("A"), eq("B"), eq("2026-11-15")))
                .thenReturn(List.of(new Offer("RAIL:R1", Mode.RAIL, "R1", "A", "B", departure,
                        departure.plusHours(1), Money.mad(8000), 10)));
        mvc.perform(post("/api/v1/quotes").header("X-API-Key", "dev-key")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total.amountMinor").value(8160));
        assertEquals("{\"items\":[{\"mode\":\"RAIL\",\"amountMinor\":8000,\"quantity\":1}]}", receivedBody);
    }

    @Test
    void quoteRouteRequiresTheApiKey() throws Exception {
        mvc.perform(post("/api/v1/quotes").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
    }
}
