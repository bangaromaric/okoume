package ga.banga.okoume.autoconfigure;

import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;

/**
 * Actuator endpoint exposing the right-sizing diagnostic at {@code /actuator/rightsizing}.
 *
 * <p>Consumers must expose it explicitly, e.g.
 * {@code management.endpoints.web.exposure.include=health,rightsizing}.
 */
@Endpoint(id = "rightsizing")
public class RightsizingEndpoint {

    private final RightsizingService service;

    public RightsizingEndpoint(RightsizingService service) {
        this.service = service;
    }

    @ReadOperation
    public RightsizingReport rightsizing() {
        return service.report();
    }
}
