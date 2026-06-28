package ga.banga.okoume.core.cost;

/**
 * The three billable dimensions of a Cloud Run service.
 *
 * <p>Surfacing the <em>dominant</em> driver is the robust, defensible output of the cost model:
 * the exact monetary amount is an estimate, but "your bill is driven by CPU, not memory" holds
 * regardless of currency precision.
 */
public enum CostDriver {
    CPU,
    MEMORY,
    REQUESTS
}
