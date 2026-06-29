package ga.banga.okoume.autoconfigure;

import com.google.auth.oauth2.GoogleCredentials;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Reads the live p99 of {@code container/memory/utilizations} for a Cloud Run service from the
 * Cloud Monitoring REST API, authenticated via Application Default Credentials.
 *
 * <p>Deliberately lightweight: Spring's {@link RestClient} + ADC token rather than the full gRPC
 * SDK. Every failure path (missing project id, no credentials, no data, API error) degrades to a
 * populated note instead of throwing — observation is a bonus, never a reason to break the endpoint.
 */
public class CloudMonitoringObserver implements MemoryObserver {

    private static final String MONITORING_HOST = "monitoring.googleapis.com";
    private static final String MONITORING_READ_SCOPE = "https://www.googleapis.com/auth/monitoring.read";

    private final OkoumeProperties properties;
    private final RestClient restClient;

    public CloudMonitoringObserver(OkoumeProperties properties) {
        this(properties, RestClient.create());
    }

    CloudMonitoringObserver(OkoumeProperties properties, RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
    }

    @Override
    public RightsizingReport.Observed observe() {
        OkoumeProperties.Observe cfg = properties.getObserve();
        String service = cfg.getService();
        String projectId = cfg.getProjectId();
        int windowDays = cfg.getWindowDays();

        if (projectId == null || projectId.isBlank()) {
            return new RightsizingReport.Observed(null,
                    "définir okoume.observe.project-id pour activer le p99");
        }

        try {
            String token = accessToken();
            long end = Instant.now().getEpochSecond();
            long start = end - MonitoringQuerySupport.windowSeconds(windowDays);

            Map<?, ?> response = restClient.get()
                    .uri(b -> b.scheme("https").host(MONITORING_HOST)
                            .path("/v3/projects/{projectId}/timeSeries")
                            .queryParam("filter", MonitoringQuerySupport.filter(service))
                            .queryParam("interval.startTime", Instant.ofEpochSecond(start).toString())
                            .queryParam("interval.endTime", Instant.ofEpochSecond(end).toString())
                            .queryParam("aggregation.alignmentPeriod", MonitoringQuerySupport.alignmentPeriod(windowDays))
                            .queryParam("aggregation.perSeriesAligner", MonitoringQuerySupport.ALIGNER)
                            .queryParam("aggregation.crossSeriesReducer", MonitoringQuerySupport.REDUCER)
                            .build(projectId))
                    .header("Authorization", "Bearer " + token)
                    .retrieve()
                    .body(Map.class);

            Double p99 = MonitoringQuerySupport.extractMaxP99(response);
            if (p99 == null) {
                return new RightsizingReport.Observed(null,
                        "aucune donnée p99 pour '" + service + "' sur " + windowDays + " j");
            }
            return new RightsizingReport.Observed(p99,
                    "p99 memory/utilizations sur " + windowDays + " j (Cloud Monitoring)");
        } catch (Exception e) {
            return new RightsizingReport.Observed(null, "Cloud Monitoring indisponible : " + e.getMessage());
        }
    }

    private static String accessToken() throws Exception {
        GoogleCredentials credentials = GoogleCredentials.getApplicationDefault()
                .createScoped(List.of(MONITORING_READ_SCOPE));
        credentials.refreshIfExpired();
        return credentials.getAccessToken().getTokenValue();
    }
}
