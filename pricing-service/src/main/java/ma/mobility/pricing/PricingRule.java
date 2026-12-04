package ma.mobility.pricing;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/** Une règle tarifaire : un code (ex. FEE_RAIL) et un pourcentage en points de base (200 = 2 %). */
@Entity
class PricingRule {
    @Id String code;
    int basisPoints;

    protected PricingRule() { }     // requis par JPA

    PricingRule(String code, int basisPoints) {
        this.code = code;
        this.basisPoints = basisPoints;
    }
}
