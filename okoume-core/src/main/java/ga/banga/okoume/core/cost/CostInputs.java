package ga.banga.okoume.core.cost;

import ga.banga.okoume.core.memory.MemorySize;

/**
 * Traffic and shape of a Cloud Run service, used to estimate monthly cost.
 *
 * @param memory          per-instance memory limit
 * @param vCpu            per-instance vCPU count
 * @param requestsPerMonth monthly request volume
 * @param avgDurationMs   average request processing time, milliseconds
 * @param minInstances    warm instances kept alive (0 = scale-to-zero)
 * @param concurrency     max concurrent requests per instance
 * @param billingMode     how instance time is billed
 */
public record CostInputs(
        MemorySize memory,
        double vCpu,
        long requestsPerMonth,
        long avgDurationMs,
        int minInstances,
        int concurrency,
        BillingMode billingMode) {

    public CostInputs {
        if (memory == null || billingMode == null) {
            throw new IllegalArgumentException("memory and billingMode must not be null");
        }
        if (vCpu <= 0 || concurrency <= 0) {
            throw new IllegalArgumentException("vCpu and concurrency must be positive");
        }
        if (requestsPerMonth < 0 || avgDurationMs < 0 || minInstances < 0) {
            throw new IllegalArgumentException("traffic values must not be negative");
        }
    }

    /** Memory expressed in GiB (the unit Cloud Run bills memory in). */
    public double memoryGib() {
        return memory.bytes() / (double) (1L << 30);
    }

    /** Returns a copy with a different memory limit (for rightsizing comparisons). */
    public CostInputs withMemory(MemorySize newMemory) {
        return new CostInputs(newMemory, vCpu, requestsPerMonth, avgDurationMs,
                minInstances, concurrency, billingMode);
    }
}
