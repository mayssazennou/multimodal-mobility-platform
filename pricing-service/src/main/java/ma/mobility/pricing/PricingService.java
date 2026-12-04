package ma.mobility.pricing;

import ma.mobility.canonical.Mode;
import ma.mobility.canonical.Money;
import ma.mobility.pricing.Quotes.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Calcule le prix total d'un voyage multimodal : sous-total + frais de service par mode - remise multimodale.
 * Le calcul est sans effet de bord : demander deux fois le même devis donne toujours la même réponse.
 */
@Service
public class PricingService {

    private static final long BASIS_POINTS = 10_000;

    private final PricingRuleRepository rules;

    public PricingService(PricingRuleRepository rules) {
        this.rules = rules;
    }

    @Transactional(readOnly = true)
    public QuoteResponse quote(QuoteRequest request) {
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw new IllegalArgumentException("au moins une ligne est requise");
        }
        try {
            // [sous-total, frais] par mode ; les lignes d'un même mode s'additionnent
            Map<Mode, long[]> perMode = new EnumMap<>(Mode.class);
            for (QuoteItem item : request.items()) {
                validate(item);
                long lineSubtotal = Math.multiplyExact(item.amountMinor(), (long) item.quantity());
                long lineFee = percentOf(lineSubtotal, basisPoints("FEE_" + item.mode()));
                long[] totals = perMode.computeIfAbsent(item.mode(), m -> new long[2]);
                totals[0] += lineSubtotal;
                totals[1] += lineFee;
            }

            long subtotal = 0, fees = 0;
            List<QuoteLine> lines = new ArrayList<>();
            for (Map.Entry<Mode, long[]> e : perMode.entrySet()) {
                subtotal += e.getValue()[0];
                fees += e.getValue()[1];
                lines.add(new QuoteLine(e.getKey(), Money.mad(e.getValue()[0]), Money.mad(e.getValue()[1])));
            }

            // remise si le voyage utilise tous les modes (train + avion + autopartage)
            long discount = perMode.size() == Mode.values().length
                    ? percentOf(subtotal + fees, basisPoints("DISCOUNT_3_MODES"))
                    : 0;

            return new QuoteResponse(Money.mad(subtotal), Money.mad(fees), Money.mad(discount),
                    Money.mad(subtotal + fees - discount), lines);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("montant trop élevé");
        }
    }

    private static void validate(QuoteItem item) {
        if (item == null) throw new IllegalArgumentException("ligne manquante");
        if (item.mode() == null) throw new IllegalArgumentException("mode manquant (RAIL, AIR ou CAR)");
        if (item.amountMinor() < 0) throw new IllegalArgumentException("amountMinor doit être >= 0");
        if (item.quantity() < 1) throw new IllegalArgumentException("quantity doit être >= 1");
    }

    /** Pourcentage d'une règle en base ; 0 si la règle n'existe pas. */
    private int basisPoints(String code) {
        return rules.findById(code).map(r -> r.basisPoints).orElse(0);
    }

    /** amount * bps / 10000, arrondi à l'unité la plus proche (montants positifs). */
    private static long percentOf(long amount, int basisPoints) {
        return (Math.multiplyExact(amount, (long) basisPoints) + BASIS_POINTS / 2) / BASIS_POINTS;
    }
}
