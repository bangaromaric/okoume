package ga.banga.okoume.demo;

import ga.banga.okoume.autoconfigure.RightsizingEndpoint;
import ga.banga.okoume.autoconfigure.RightsizingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class OkoumeDemoApplicationTests {

    @Autowired
    private RightsizingService rightsizingService;

    @Autowired
    private RightsizingEndpoint rightsizingEndpoint;

    @Test
    void contextLoadsAndStarterIsWired() {
        assertThat(rightsizingService).isNotNull();
        assertThat(rightsizingEndpoint).isNotNull();
    }

    @Test
    void endpointReturnsASeparatedReport() {
        var report = rightsizingEndpoint.rightsizing();
        assertThat(report.measured().memoryLimit()).isNotBlank();
        assertThat(report.estimated().cost().currency()).isEqualTo("XAF");
        assertThat(report.confidence()).containsKey("measured");
    }
}
