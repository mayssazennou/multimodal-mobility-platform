package ma.mobility.pricing;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Règles de démonstration : frais train 2 %, avion 3 %, voiture 5 % ; remise 5 % avec les trois modes. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pricing-test",
        "spring.datasource.username=sa",
        "spring.datasource.password="})
@AutoConfigureMockMvc
class PricingContractTest {

    @Autowired MockMvc mvc;

    private static final String RAIL = "{\"mode\":\"RAIL\",\"amountMinor\":8000,\"quantity\":1}";
    private static final String AIR = "{\"mode\":\"AIR\",\"amountMinor\":160000,\"quantity\":1}";
    private static final String CAR = "{\"mode\":\"CAR\",\"amountMinor\":60000,\"quantity\":1}";

    private org.springframework.test.web.servlet.ResultActions quote(String body) throws Exception {
        return mvc.perform(post("/v1/quotes").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void singleRailLineGetsItsFeeAndNoDiscount() throws Exception {
        quote("{\"items\":[" + RAIL + "]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal.amountMinor").value(8000))
                .andExpect(jsonPath("$.fees.amountMinor").value(160))
                .andExpect(jsonPath("$.discount.amountMinor").value(0))
                .andExpect(jsonPath("$.total.amountMinor").value(8160))
                .andExpect(jsonPath("$.total.currency").value("MAD"));
    }

    @Test
    void quantityMultipliesTheUnitPrice() throws Exception {
        quote("{\"items\":[{\"mode\":\"RAIL\",\"amountMinor\":8000,\"quantity\":2}]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal.amountMinor").value(16000))
                .andExpect(jsonPath("$.total.amountMinor").value(16320));
    }

    @Test
    void twoModesGetNoMultimodalDiscount() throws Exception {
        quote("{\"items\":[" + RAIL + "," + AIR + "]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fees.amountMinor").value(4960))
                .andExpect(jsonPath("$.discount.amountMinor").value(0))
                .andExpect(jsonPath("$.total.amountMinor").value(172960));
    }

    @Test
    void threeModesGetTheMultimodalDiscount() throws Exception {
        quote("{\"items\":[" + RAIL + "," + AIR + "," + CAR + "]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal.amountMinor").value(228000))
                .andExpect(jsonPath("$.fees.amountMinor").value(7960))
                .andExpect(jsonPath("$.discount.amountMinor").value(11798))
                .andExpect(jsonPath("$.total.amountMinor").value(224162))
                .andExpect(jsonPath("$.lines.length()").value(3));
    }

    @Test
    void invalidRequestsAre400() throws Exception {
        quote("{\"items\":[]}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        quote("{\"items\":[{\"mode\":\"RAIL\",\"amountMinor\":8000,\"quantity\":0}]}").andExpect(status().isBadRequest());
        quote("{\"items\":[{\"mode\":\"BATEAU\",\"amountMinor\":8000,\"quantity\":1}]}").andExpect(status().isBadRequest());
    }
}
