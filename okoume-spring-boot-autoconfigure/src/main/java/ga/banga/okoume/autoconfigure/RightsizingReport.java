package ga.banga.okoume.autoconfigure;

import java.util.List;
import java.util.Map;

/**
 * The serialized diagnostic returned by {@code GET /actuator/rightsizing}.
 *
 * <p>Mirrors the documented contract: a {@code measured} block (exact, read from the runtime), an
 * {@code estimated} block (what-if heap + cost, with explicit {@code assumptions}/{@code confidence}),
 * an {@code observed} placeholder, and a {@code suggestion}.
 */
public record RightsizingReport(
        Measured measured,
        Estimated estimated,
        Observed observed,
        SuggestionView suggestion,
        List<String> assumptions,
        Map<String, String> confidence) {

    /** Read from JMX/cgroup — exact. */
    public record Measured(
            String memoryLimit,
            String actualMaxHeap,
            String actualMaxMetaspace,
            String reservedCodeCache,
            String threadStackSize,
            int liveThreadCount,
            long loadedClassCount,
            String source) {
    }

    /** Recomputed — estimates with error bars. */
    public record Estimated(WhatIf whatIf, CostView cost) {
    }

    /** Heap the buildpack-default sizing (250 threads) would produce at this memory tier. */
    public record WhatIf(
            String memoryLimit,
            int threadCountAssumed,
            String metaspace,
            String nonHeapTotal,
            String computedHeap,
            String oomRisk,
            String projectedHeapAfterFix) {
    }

    public record CostView(
            String currency,
            long estPerMonth,
            String dominantDriver,
            Map<String, Double> breakdown) {
    }

    /** Live p99 (Phase 2). Null until Cloud Monitoring observation is configured. */
    public record Observed(Double memoryUtilizationP99, String note) {
    }

    public record SuggestionView(String action, List<String> options) {
    }
}
