package ga.banga.okoume.core.cost;

import java.util.Map;

/**
 * Estimated monthly Cloud Run cost, broken down by driver.
 *
 * <p>{@code totalUsd} and the per-driver USD amounts are <em>after</em> the free tier.
 * {@code dominantDriver} and {@code shares} are computed from the <em>pre</em>-free-tier costs, so
 * the qualitative "where does the money pressure come from" signal survives even when the bill is
 * entirely absorbed by the free tier.
 *
 * @param totalUsd       total monthly cost in USD (post free tier)
 * @param cpuUsd         CPU component (post free tier)
 * @param memoryUsd      memory component (post free tier)
 * @param requestsUsd    requests component (post free tier)
 * @param dominantDriver the driver with the largest cost pressure
 * @param shares         pre-free-tier cost share per driver (sums to ~1.0)
 */
public record CostEstimate(
        double totalUsd,
        double cpuUsd,
        double memoryUsd,
        double requestsUsd,
        CostDriver dominantDriver,
        Map<CostDriver, Double> shares) {

    public Money totalIn(Currency currency) {
        return Money.fromUsd(totalUsd, currency);
    }

    public double dominantSharePercent() {
        return shares.getOrDefault(dominantDriver, 0.0) * 100.0;
    }
}
