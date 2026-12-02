package ma.mobility.gateway;

import ma.mobility.canonical.Mode;
import ma.mobility.canonical.Money;
import ma.mobility.canonical.Offer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Les opérateurs sont simulés : on teste uniquement ce que fait la gateway (sécurité, agrégation, panne partielle). */
@SpringBootTest
@AutoConfigureMockMvc
class SearchControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean OperatorClient operators;

    private static Offer offer(Mode mode, String ref, int hour) {
        LocalDateTime dep = LocalDateTime.of(2026, 11, 15, hour, 0);
        return new Offer(mode + ":" + ref, mode, ref, "A", "B", dep, dep.plusHours(1), Money.mad(1000), 10);
    }

    @Test
    void withoutApiKeyIs401() throws Exception {
        mvc.perform(get("/api/v1/search?origin=A&destination=B&date=2026-11-15"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aggregatesOffersSortedByDeparture() throws Exception {
        when(operators.search(eq(Mode.RAIL), any(), any(), any())).thenReturn(List.of(offer(Mode.RAIL, "R1", 9)));
        when(operators.search(eq(Mode.AIR), any(), any(), any())).thenReturn(List.of(offer(Mode.AIR, "F1", 7)));
        when(operators.search(eq(Mode.CAR), any(), any(), any())).thenReturn(List.of());

        mvc.perform(get("/api/v1/search?origin=A&destination=B&date=2026-11-15").header("X-API-Key", "dev-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offers.length()").value(2))
                .andExpect(jsonPath("$.offers[0].mode").value("AIR"))   // 7h avant 9h
                .andExpect(jsonPath("$.unavailable.length()").value(0));
    }

    @Test
    void oneOperatorDownStillAnswersWithTheOthers() throws Exception {
        when(operators.search(eq(Mode.RAIL), any(), any(), any())).thenReturn(List.of(offer(Mode.RAIL, "R1", 9)));
        when(operators.search(eq(Mode.AIR), any(), any(), any())).thenThrow(new RuntimeException("connexion refusée"));
        when(operators.search(eq(Mode.CAR), any(), any(), any())).thenReturn(List.of());

        mvc.perform(get("/api/v1/search?origin=A&destination=B&date=2026-11-15").header("X-API-Key", "dev-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offers.length()").value(1))
                .andExpect(jsonPath("$.unavailable[0]").value("AIR"));
    }

    @Test
    void badDateIs400() throws Exception {
        mvc.perform(get("/api/v1/search?origin=A&destination=B&date=demain").header("X-API-Key", "dev-key"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }
}
