package ga.banga.okoume.autoconfigure;

import ga.banga.okoume.core.cost.Currency;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for Okoumé, bound from the {@code okoume.*} namespace.
 */
@ConfigurationProperties(prefix = "okoume")
public class OkoumeProperties {

    /** Master switch for the auto-configuration. */
    private boolean enabled = true;

    private final Cost cost = new Cost();
    private final Observe observe = new Observe();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Cost getCost() {
        return cost;
    }

    public Observe getObserve() {
        return observe;
    }

    /** Traffic profile used to estimate monthly cost. */
    public static class Cost {

        /** Expected monthly request volume. */
        private long requestsPerMonth = 2_000_000L;

        /** Average request processing time, in milliseconds. */
        private long avgDurationMs = 200L;

        /** Warm instances kept alive (0 = scale-to-zero). */
        private int minInstances = 0;

        /** Max concurrent requests per instance. */
        private int concurrency = 80;

        /** vCPU allocated per instance. */
        private double vCpu = 1.0;

        /** Currency to report the estimate in. */
        private Currency currency = Currency.XAF;

        /** Pricing region tier (1 = Tier 1). */
        private int regionTier = 1;

        public long getRequestsPerMonth() {
            return requestsPerMonth;
        }

        public void setRequestsPerMonth(long requestsPerMonth) {
            this.requestsPerMonth = requestsPerMonth;
        }

        public long getAvgDurationMs() {
            return avgDurationMs;
        }

        public void setAvgDurationMs(long avgDurationMs) {
            this.avgDurationMs = avgDurationMs;
        }

        public int getMinInstances() {
            return minInstances;
        }

        public void setMinInstances(int minInstances) {
            this.minInstances = minInstances;
        }

        public int getConcurrency() {
            return concurrency;
        }

        public void setConcurrency(int concurrency) {
            this.concurrency = concurrency;
        }

        public double getVCpu() {
            return vCpu;
        }

        public void setVCpu(double vCpu) {
            this.vCpu = vCpu;
        }

        public Currency getCurrency() {
            return currency;
        }

        public void setCurrency(Currency currency) {
            this.currency = currency;
        }

        public int getRegionTier() {
            return regionTier;
        }

        public void setRegionTier(int regionTier) {
            this.regionTier = regionTier;
        }
    }

    /** Optional live observation via Cloud Monitoring (Phase 2). */
    public static class Observe {

        /** Cloud Run service name to read p99 memory utilization for. Null = disabled. */
        private String service;

        /** GCP project id that owns the metrics. Required when observation is enabled. */
        private String projectId;

        /** Look-back window, in days. */
        private int windowDays = 30;

        public String getService() {
            return service;
        }

        public void setService(String service) {
            this.service = service;
        }

        public String getProjectId() {
            return projectId;
        }

        public void setProjectId(String projectId) {
            this.projectId = projectId;
        }

        public int getWindowDays() {
            return windowDays;
        }

        public void setWindowDays(int windowDays) {
            this.windowDays = windowDays;
        }
    }
}
