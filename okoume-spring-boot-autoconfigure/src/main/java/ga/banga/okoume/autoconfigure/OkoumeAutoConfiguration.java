package ga.banga.okoume.autoconfigure;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Auto-configuration for Okoumé.
 *
 * <p>Active unless {@code okoume.enabled=false}. The actuator endpoint is registered only when
 * actuator is on the classpath, so the starter never forces it on consumers who do not use it.
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "okoume", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(OkoumeProperties.class)
public class OkoumeAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public CgroupMemoryLimitReader okoumeCgroupMemoryLimitReader() {
        return new CgroupMemoryLimitReader();
    }

    @Bean
    @ConditionalOnMissingBean
    public MeasuredMemoryReader okoumeMeasuredMemoryReader(CgroupMemoryLimitReader reader) {
        return new MeasuredMemoryReader(reader);
    }

    @Bean
    @ConditionalOnMissingBean
    public RightsizingService okoumeRightsizingService(MeasuredMemoryReader reader, OkoumeProperties properties,
                                                       ObjectProvider<MemoryObserver> observers) {
        return new RightsizingService(reader, properties, observers);
    }

    @Bean
    @ConditionalOnMissingBean
    public StartupDiagnosticLogger okoumeStartupDiagnosticLogger(RightsizingService service) {
        return new StartupDiagnosticLogger(service);
    }

    /** Registered only when Spring Boot Actuator is present. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.boot.actuate.endpoint.annotation.Endpoint")
    static class ActuatorEndpointConfiguration {

        @Bean
        @ConditionalOnMissingBean
        public RightsizingEndpoint okoumeRightsizingEndpoint(RightsizingService service) {
            return new RightsizingEndpoint(service);
        }
    }

    /**
     * Phase 2 — live observation. Registered only when the Google auth library and Spring's
     * RestClient are present AND a target service is configured via {@code okoume.observe.service}.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = {
            "com.google.auth.oauth2.GoogleCredentials",
            "org.springframework.web.client.RestClient"
    })
    @ConditionalOnProperty(prefix = "okoume.observe", name = "service")
    static class MonitoringObserveConfiguration {

        @Bean
        @ConditionalOnMissingBean
        public MemoryObserver okoumeCloudMonitoringObserver(OkoumeProperties properties) {
            return new CloudMonitoringObserver(properties);
        }
    }
}
