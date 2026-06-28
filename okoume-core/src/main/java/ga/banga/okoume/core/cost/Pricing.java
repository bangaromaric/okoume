package ga.banga.okoume.core.cost;

/**
 * Cloud Run pricing constants (2026, Tier&nbsp;1 region, CPU always allocated).
 *
 * @param freeVcpuSeconds      monthly free vCPU-seconds
 * @param freeGibSeconds       monthly free GiB-seconds
 * @param freeRequests         monthly free requests
 * @param vcpuRatePerSecond    USD per vCPU-second beyond the free tier
 * @param gibRatePerSecond     USD per GiB-second beyond the free tier
 * @param requestRatePerMillion USD per million requests beyond the free tier
 */
public record Pricing(
        long freeVcpuSeconds,
        long freeGibSeconds,
        long freeRequests,
        double vcpuRatePerSecond,
        double gibRatePerSecond,
        double requestRatePerMillion) {

    /** Tier 1 (e.g. us-central1), CPU always allocated. */
    public static Pricing cloudRun2026() {
        return new Pricing(
                180_000L,
                360_000L,
                2_000_000L,
                0.000024,
                0.0000025,
                0.40);
    }

    /** Tier 1, CPU allocated only during request processing (request-based billing). */
    public static Pricing cloudRun2026RequestBased() {
        return new Pricing(
                180_000L,
                360_000L,
                2_000_000L,
                0.0000336,
                0.0000035,
                0.40);
    }
}
