package ga.banga.okoume.autoconfigure;

import java.util.List;
import java.util.Map;

/**
 * Pure helpers for building the Cloud Monitoring query and parsing its response — extracted so the
 * filter, window maths and JSON walk are unit-testable without any network or GCP credentials.
 */
final class MonitoringQuerySupport {

    /** The Cloud Run memory utilization metric (a distribution, hence the percentile aligner). */
    static final String METRIC_TYPE = "run.googleapis.com/container/memory/utilizations";

    /** 99th-percentile aligner: extracts p99 from the distribution-valued metric. */
    static final String ALIGNER = "ALIGN_PERCENTILE_99";

    /** Worst case across instances of the service. */
    static final String REDUCER = "REDUCE_MAX";

    private MonitoringQuerySupport() {
    }

    /** Monitoring filter selecting the memory-utilization metric for one Cloud Run service. */
    static String filter(String serviceName) {
        return "metric.type=\"" + METRIC_TYPE + "\" "
                + "AND resource.labels.service_name=\"" + serviceName + "\"";
    }

    /** Look-back window in seconds (clamped to at least one day). */
    static long windowSeconds(int windowDays) {
        return Math.max(1, windowDays) * 86_400L;
    }

    /** Alignment period string expected by the API, e.g. {@code "2592000s"}. */
    static String alignmentPeriod(int windowDays) {
        return windowSeconds(windowDays) + "s";
    }

    /**
     * Walks the {@code timeSeries[].points[].value.doubleValue} of a Monitoring REST response
     * (deserialized to plain maps/lists) and returns the maximum, or {@code null} if absent.
     */
    static Double extractMaxP99(Map<?, ?> response) {
        if (response == null || !(response.get("timeSeries") instanceof List<?> series)) {
            return null;
        }
        double max = Double.NEGATIVE_INFINITY;
        boolean found = false;
        for (Object s : series) {
            if (!(s instanceof Map<?, ?> ts) || !(ts.get("points") instanceof List<?> points)) {
                continue;
            }
            for (Object p : points) {
                if (p instanceof Map<?, ?> point
                        && point.get("value") instanceof Map<?, ?> value
                        && value.get("doubleValue") instanceof Number n) {
                    max = Math.max(max, n.doubleValue());
                    found = true;
                }
            }
        }
        return found ? max : null;
    }
}
