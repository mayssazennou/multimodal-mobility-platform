package ma.mobility.gateway;

import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import ma.mobility.canonical.Mode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Faux opérateur HTTP : on vérifie QUAND le circuit breaker s'ouvre (503 oui, 409 non). */
class OperatorClientTest {

    private HttpServer server;
    private final AtomicInteger hits = new AtomicInteger();
    private volatile int status = 503;

    @BeforeEach
    void startFakeOperator() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/v1/offers", exchange -> {
            hits.incrementAndGet();
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopFakeOperator() {
        server.stop(0);
    }

    private OperatorClient client() {
        String url = "http://localhost:" + server.getAddress().getPort() + "/v1";
        return new OperatorClient(url, url, url, 3, 3, 30);   // 3 appels minimum, ouvert 30 s
    }

    @Test
    void repeated503OpensTheCircuitOfThatOperatorOnly() {
        OperatorClient operators = client();
        for (int i = 0; i < 3; i++) {
            assertThrows(HttpServerErrorException.class, () -> operators.search(Mode.RAIL, "A", "B", "2026-11-15"));
        }
        // 4e appel : le circuit RAIL est ouvert, l'opérateur n'est plus appelé
        assertThrows(CallNotPermittedException.class, () -> operators.search(Mode.RAIL, "A", "B", "2026-11-15"));
        assertEquals(3, hits.get());

        // le circuit AIR est indépendant : il laisse encore passer l'appel
        assertThrows(HttpServerErrorException.class, () -> operators.search(Mode.AIR, "A", "B", "2026-11-15"));
        assertEquals(4, hits.get());
    }

    @Test
    void businessRefusalsDoNotOpenTheCircuit() {
        status = 409;
        OperatorClient operators = client();
        for (int i = 0; i < 10; i++) {
            assertThrows(HttpClientErrorException.class, () -> operators.search(Mode.RAIL, "A", "B", "2026-11-15"));
        }
        assertEquals(10, hits.get());   // toujours appelé : le circuit est resté fermé
    }
}
