package ga.banga.okoume.autoconfigure;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MonitoringQuerySupportTest {

    @Test
    void filterTargetsTheMemoryMetricForOneService() {
        String filter = MonitoringQuerySupport.filter("okoume");

        assertThat(filter)
                .contains("metric.type=\"run.googleapis.com/container/memory/utilizations\"")
                .contains("resource.labels.service_name=\"okoume\"");
    }

    @Test
    void windowMathsClampToAtLeastOneDay() {
        assertThat(MonitoringQuerySupport.windowSeconds(30)).isEqualTo(2_592_000L);
        assertThat(MonitoringQuerySupport.windowSeconds(0)).isEqualTo(86_400L);
        assertThat(MonitoringQuerySupport.alignmentPeriod(30)).isEqualTo("2592000s");
    }

    @Test
    void extractsMaxP99AcrossSeriesAndPoints() {
        Map<String, Object> response = Map.of("timeSeries", List.of(
                Map.of("points", List.of(
                        Map.of("value", Map.of("doubleValue", 0.62)),
                        Map.of("value", Map.of("doubleValue", 0.71)))),
                Map.of("points", List.of(
                        Map.of("value", Map.of("doubleValue", 0.55))))));

        Double p99 = MonitoringQuerySupport.extractMaxP99(response);

        assertThat(p99).isEqualTo(0.71);
    }

    @Test
    void returnsNullWhenNoData() {
        assertThat(MonitoringQuerySupport.extractMaxP99(Map.of())).isNull();
        assertThat(MonitoringQuerySupport.extractMaxP99(null)).isNull();
        assertThat(MonitoringQuerySupport.extractMaxP99(Map.of("timeSeries", List.of()))).isNull();
    }
}
