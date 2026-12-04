package ma.mobility.pricing;

import ma.mobility.canonical.Mode;
import ma.mobility.canonical.Money;

import java.util.List;

/** Format JSON de POST /v1/quotes. Les montants sont en unité mineure (centimes), comme partout. */
public final class Quotes {
    private Quotes() { }

    /** Une ligne du voyage : le prix unitaire vu dans la recherche, et le nombre de places ou véhicules. */
    public record QuoteItem(Mode mode, long amountMinor, int quantity) { }

    public record QuoteRequest(List<QuoteItem> items) { }

    /** Détail par mode (les lignes d'un même mode sont regroupées). */
    public record QuoteLine(Mode mode, Money subtotal, Money fee) { }

    public record QuoteResponse(Money subtotal, Money fees, Money discount, Money total, List<QuoteLine> lines) { }
}
