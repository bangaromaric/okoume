package ga.banga.okoume.core.cost;

/**
 * How Cloud Run bills instance time. Sealed: exactly two modes.
 *
 * <ul>
 *   <li>{@link CpuAlwaysAllocated} — instances are billed for their whole lifetime, including
 *       idle {@code min-instances}. CPU stays available between requests.</li>
 *   <li>{@link CpuPerRequest} — instances are billed only while processing requests.</li>
 * </ul>
 */
public sealed interface BillingMode permits BillingMode.CpuAlwaysAllocated, BillingMode.CpuPerRequest {

    /** Seconds in a 30-day month. */
    long SECONDS_PER_MONTH = 2_592_000L;

    /** Billable instance-seconds for the month, given the traffic profile. */
    double instanceSeconds(CostInputs inputs);

    /** Time spent actively processing requests (instances busy), in seconds. */
    default double requestProcessingSeconds(CostInputs inputs) {
        int concurrency = Math.max(1, inputs.concurrency());
        return inputs.requestsPerMonth() * (inputs.avgDurationMs() / 1000.0) / concurrency;
    }

    /** Tier 1: idle min-instances are billed plus request-driven scale-out. */
    record CpuAlwaysAllocated() implements BillingMode {
        @Override
        public double instanceSeconds(CostInputs inputs) {
            double alwaysOn = (double) inputs.minInstances() * SECONDS_PER_MONTH;
            return alwaysOn + requestProcessingSeconds(inputs);
        }
    }

    /** Tier 2: billed only while requests are in flight. */
    record CpuPerRequest() implements BillingMode {
        @Override
        public double instanceSeconds(CostInputs inputs) {
            return requestProcessingSeconds(inputs);
        }
    }

    static BillingMode alwaysAllocated() {
        return new CpuAlwaysAllocated();
    }

    static BillingMode perRequest() {
        return new CpuPerRequest();
    }
}
