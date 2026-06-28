package ga.banga.okoume.core.cost;

/**
 * Currencies the cost model can report in. Cloud Run is priced in USD; other currencies are a
 * convenience conversion at a configurable, deliberately approximate rate (the FCFA figure is an
 * order of magnitude, not an invoice).
 */
public enum Currency {

    USD("$", 1.0, 2),
    /** Central African CFA franc. Rate is pegged-ish and configurable; ~600 XAF per USD. */
    XAF("FCFA", 600.0, 0);

    private final String symbol;
    private final double perUsd;
    private final int scale;

    Currency(String symbol, double perUsd, int scale) {
        this.symbol = symbol;
        this.perUsd = perUsd;
        this.scale = scale;
    }

    public String symbol() {
        return symbol;
    }

    /** Units of this currency per one US dollar. */
    public double perUsd() {
        return perUsd;
    }

    public int scale() {
        return scale;
    }
}
