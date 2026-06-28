package ga.banga.okoume.demo;

import ga.banga.okoume.core.memory.HeapCalculation;
import ga.banga.okoume.core.memory.MemoryCalculator;
import ga.banga.okoume.core.memory.MemoryCalculatorInputs;
import ga.banga.okoume.core.memory.MemorySize;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves Okoumé's pure-Java engine reproduces the JVM flags the Paketo buildpack actually bakes
 * into the Cloud Run image — turning "I estimate" into "I verified against the source of truth".
 *
 * <p>Opt-in (needs Docker + a pre-built image). Excluded from {@code mvnw verify} by default; run with:
 * <pre>
 *   ./mvnw.cmd -pl okoume-demo -am spring-boot:build-image
 *   ./mvnw.cmd -pl okoume-demo verify -Pbuildpack
 * </pre>
 *
 * <p>Runs at 1&nbsp;GiB (not 512&nbsp;Mi): with the buildpack-default 250 threads, 512&nbsp;Mi yields a
 * negative heap and the memory calculator <em>refuses to start</em> — exactly the trap Okoumé warns
 * about. 1&nbsp;GiB produces a valid configuration we can compare against.
 */
@Tag("buildpack")
class OkoumeBuildpackValidationIT {

    private static final DockerImageName IMAGE = DockerImageName.parse("okoume/demo:latest");
    private static final long CONTAINER_MEMORY = 1L << 30; // 1 GiB
    private static final long TOLERANCE_BYTES = 5L << 20;  // 5 MiB

    private static final Pattern XMX = Pattern.compile("-Xmx(\\d+)([KMG])");
    private static final Pattern METASPACE = Pattern.compile("-XX:MaxMetaspaceSize=(\\d+)([KMG])");
    private static final Pattern THREADS = Pattern.compile("Thread Count:\\s*(\\d+)");
    private static final Pattern CLASSES = Pattern.compile("Loaded Class Count:\\s*(\\d+)");
    private static final Pattern TOTAL = Pattern.compile("Total Memory:\\s*(\\d+)([KMG])");

    @Test
    void coreReproducesBuildpackJvmFlags() {
        try (GenericContainer<?> container = new GenericContainer<>(IMAGE)
                .withCreateContainerCmdModifier(cmd ->
                        cmd.getHostConfig().withMemory(CONTAINER_MEMORY))
                .waitingFor(Wait.forLogMessage(".*Calculated JVM Memory Configuration.*", 1)
                        .withStartupTimeout(Duration.ofMinutes(3)))) {

            container.start();
            String logs = container.getLogs();

            long buildpackXmx = parseJvmSize(logs, XMX, "-Xmx");
            long buildpackMetaspace = parseJvmSize(logs, METASPACE, "MaxMetaspaceSize");
            int threadCount = parseInt(logs, THREADS, "Thread Count");
            long classCount = parseInt(logs, CLASSES, "Loaded Class Count");
            long totalMemory = parseJvmSize(logs, TOTAL, "Total Memory");

            MemoryCalculatorInputs inputs = new MemoryCalculatorInputs(
                    new MemorySize(totalMemory),
                    MemoryCalculatorInputs.DEFAULT_HEADROOM_PERCENT,
                    MemoryCalculatorInputs.DEFAULT_DIRECT_MEMORY,
                    classCount,
                    threadCount,
                    MemoryCalculatorInputs.DEFAULT_THREAD_STACK,
                    MemoryCalculatorInputs.DEFAULT_CODE_CACHE);

            HeapCalculation engine = MemoryCalculator.calculate(inputs);

            assertThat(engine.computedHeap().bytes())
                    .as("okoume-core -Xmx must match the buildpack's -Xmx")
                    .isCloseTo(buildpackXmx, org.assertj.core.data.Offset.offset(TOLERANCE_BYTES));
            assertThat(engine.breakdown().metaspace().bytes())
                    .as("okoume-core metaspace must match the buildpack's MaxMetaspaceSize")
                    .isCloseTo(buildpackMetaspace, org.assertj.core.data.Offset.offset(TOLERANCE_BYTES));
        }
    }

    /** Parses a JVM-style size (K/M/G are binary multiples). */
    private static long parseJvmSize(String logs, Pattern pattern, String what) {
        Matcher m = pattern.matcher(logs);
        if (!m.find()) {
            throw new AssertionError("could not find " + what + " in buildpack output:\n" + logs);
        }
        long value = Long.parseLong(m.group(1));
        long unit = switch (m.group(2)) {
            case "K" -> 1L << 10;
            case "M" -> 1L << 20;
            case "G" -> 1L << 30;
            default -> 1L;
        };
        return value * unit;
    }

    private static int parseInt(String logs, Pattern pattern, String what) {
        Matcher m = pattern.matcher(logs);
        if (!m.find()) {
            throw new AssertionError("could not find " + what + " in buildpack output:\n" + logs);
        }
        return Integer.parseInt(m.group(1));
    }
}
