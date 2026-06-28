package ga.banga.okoume.autoconfigure;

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
    public RightsizingService okoumeRightsizingService(MeasuredMemoryReader reader, OkoumeProperties properties) {
        return new RightsizingService(reader, properties);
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
}
