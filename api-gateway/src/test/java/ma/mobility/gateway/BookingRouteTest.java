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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** La saga est simulée par un petit serveur HTTP : on vérifie ce que la gateway lui transmet et ce qu'elle renvoie. */
@SpringBootTest
@AutoConfigureMockMvc
class BookingRouteTest {

    private static volatile String receivedKey;
    private static volatile String receivedBody;
    private static final HttpServer fakeSaga = startFakeSaga();

    private static HttpServer startFakeSaga() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/bookings", exchange -> {
                if ("POST".equals(exchange.getRequestMethod())) {
                    receivedKey = exchange.getRequestHeaders().getFirst("Idempotency-Key");
                    receivedBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                    byte[] out = "{\"sagaId\":\"abc\",\"state\":\"CONFIRMED\"}".getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, out.length);
                    exchange.getResponseBody().write(out);
                } else {
                    exchange.sendResponseHeaders(404, -1);   // GET : réservation inconnue
                }
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void sagaUrl(DynamicPropertyRegistry registry) {
        registry.add("saga.url", () -> "http://localhost:" + fakeSaga.getAddress().getPort());
    }

    @Autowired MockMvc mvc;

    private static final String BODY = "{\"railOfferId\":\"RAIL:R1\",\"airOfferId\":\"AIR:F1\",\"carVehicleId\":\"CAR:C1\",\"seats\":1}";

    @Test
    void forwardsBookingToSagaWithItsIdempotencyKey() throws Exception {
        mvc.perform(post("/api/v1/bookings").header("X-API-Key", "dev-key").header("Idempotency-Key", "k-1")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("CONFIRMED"));
        assertEquals("k-1", receivedKey);
        assertEquals(BODY, receivedBody);
    }

    @Test
    void missingIdempotencyKeyIs400() throws Exception {
        mvc.perform(post("/api/v1/bookings").header("X-API-Key", "dev-key")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void sagaAnswersAreRelayedAsIs() throws Exception {
        mvc.perform(get("/api/v1/bookings/6f1c1b0e-8c1a-4c55-9a5b-0f6f7a1d2e3f").header("X-API-Key", "dev-key"))
                .andExpect(status().isNotFound());
    }

    @Test
    void unauthorizedUsesTheCommonErrorFormat() throws Exception {
        mvc.perform(post("/api/v1/bookings").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.correlationId").exists());
    }
}
