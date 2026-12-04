package ma.mobility.pricing;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import java.util.List;

@SpringBootApplication
public class PricingApplication {

    public static void main(String[] args) {
        SpringApplication.run(PricingApplication.class, args);
    }

    /**
     * Règles tarifaires de départ (insérées une seule fois), en points de base : 100 = 1 %.
     * Valeurs de démonstration, à ajuster à volonté : elles sont lues en base à chaque devis.
     */
    @Bean
    ApplicationRunner seedRules(PricingRuleRepository rules) {
        return args -> {
            if (rules.count() > 0) return;
            rules.saveAll(List.of(
                    new PricingRule("FEE_RAIL", 200),            // frais de service train : 2 %
                    new PricingRule("FEE_AIR", 300),             // frais de service avion : 3 %
                    new PricingRule("FEE_CAR", 500),             // frais de service autopartage : 5 %
                    new PricingRule("DISCOUNT_3_MODES", 500)));  // remise 5 % si le voyage utilise les 3 modes
        };
    }
}
