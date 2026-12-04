package ma.mobility.gateway;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    private static final String BODY = "{\"items\":[{\"mode\":\"RAIL\",\"amountMinor\":8000,\"quantity\":1}]}";

    @Test
    void forwardsTheQuoteRequestAndRelaysTheAnswer() throws Exception {
        mvc.perform(post("/api/v1/quotes").header("X-API-Key", "dev-key")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total.amountMinor").value(8160));
        assertEquals(BODY, receivedBody);
    }

    @Test
    void quoteRouteRequiresTheApiKey() throws Exception {
        mvc.perform(post("/api/v1/quotes").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
    }
}
