package ga.banga.okoume.demo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Minimal Spring Boot app that consumes the Okoumé starter.
 *
 * <p>Run it and hit {@code /actuator/rightsizing}; watch the startup log for the
 * "Mesuré / Estimation" diagnostic. Also the host of the buildpack-validation integration test.
 */
@SpringBootApplication
@RestController
public class OkoumeDemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(OkoumeDemoApplication.class, args);
    }

    @GetMapping("/hello")
    public String hello() {
        return "Mbolo! Okoumé garde ta JVM légère. 🌳";
    }
}
