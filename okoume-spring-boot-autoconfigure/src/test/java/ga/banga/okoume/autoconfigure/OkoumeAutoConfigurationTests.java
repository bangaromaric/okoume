package ga.banga.okoume.autoconfigure;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class OkoumeAutoConfigurationTests {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OkoumeAutoConfiguration.class));

    @Test
    void registersCoreBeansByDefault() {
        runner.run(ctx -> assertThat(ctx)
                .hasSingleBean(RightsizingService.class)
                .hasSingleBean(MeasuredMemoryReader.class)
                .hasSingleBean(CgroupMemoryLimitReader.class)
                .hasSingleBean(StartupDiagnosticLogger.class)
                .hasSingleBean(OkoumeProperties.class));
    }

    @Test
    void registersEndpointWhenActuatorPresent() {
        runner.run(ctx -> assertThat(ctx).hasSingleBean(RightsizingEndpoint.class));
    }

    @Test
    void omitsEndpointWhenActuatorAbsent() {
        runner.withClassLoader(new FilteredClassLoader(
                        org.springframework.boot.actuate.endpoint.annotation.Endpoint.class))
                .run(ctx -> assertThat(ctx)
                        .doesNotHaveBean(RightsizingEndpoint.class)
                        .hasSingleBean(RightsizingService.class));
    }

    @Test
    void omitsObserverWhenNoServiceConfigured() {
        runner.run(ctx -> assertThat(ctx).doesNotHaveBean(MemoryObserver.class));
    }

    @Test
    void registersObserverWhenServiceConfigured() {
        runner.withPropertyValues("okoume.observe.service=okoume", "okoume.observe.project-id=demo")
                .run(ctx -> assertThat(ctx).hasSingleBean(MemoryObserver.class));
    }

    @Test
    void omitsObserverWhenAuthLibraryAbsent() {
        runner.withClassLoader(new FilteredClassLoader(com.google.auth.oauth2.GoogleCredentials.class))
                .withPropertyValues("okoume.observe.service=okoume")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(MemoryObserver.class));
    }

    @Test
    void disabledByProperty() {
        runner.withPropertyValues("okoume.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(RightsizingService.class));
    }

    @Test
    void bindsCostProperties() {
        runner.withPropertyValues(
                        "okoume.cost.requests-per-month=5000000",
                        "okoume.cost.min-instances=1",
                        "okoume.cost.currency=USD")
                .run(ctx -> {
                    OkoumeProperties props = ctx.getBean(OkoumeProperties.class);
                    assertThat(props.getCost().getRequestsPerMonth()).isEqualTo(5_000_000L);
                    assertThat(props.getCost().getMinInstances()).isEqualTo(1);
                    assertThat(props.getCost().getCurrency().name()).isEqualTo("USD");
                });
    }

    @Test
    void reportSeparatesMeasuredFromEstimated() {
        runner.run(ctx -> {
            RightsizingReport report = ctx.getBean(RightsizingService.class).report();
            assertThat(report.measured().memoryLimit()).isNotBlank();
            assertThat(report.measured().loadedClassCount()).isPositive();
            assertThat(report.estimated().whatIf().threadCountAssumed()).isEqualTo(250);
            assertThat(report.confidence()).containsEntry("measured", "exact");
            assertThat(report.assumptions()).isNotEmpty();
        });
    }
}
