package ga.banga.okoume.core.memory;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MemoryCalculatorTest {

    // A representative Spring Boot app: ~15 000 loaded classes -> metaspace ~101 MB.
    private static final long CLASS_COUNT = 15_000;

    @Test
    @DisplayName("512Mi with the buildpack-default 250 threads yields a NEGATIVE heap -> OOM (HIGH)")
    void defaultThreadsOn512MiOoms() {
        MemoryCalculatorInputs in = MemoryCalculatorInputs.withDefaults(MemorySize.parse("512Mi"), CLASS_COUNT);

        HeapCalculation result = MemoryCalculator.calculate(in);

        // total 536_870_912 - nonHeap 625_288_000 = -88_417_088
        assertThat(result.computedHeap().bytes()).isEqualTo(-88_417_088L);
        assertThat(result.computedHeap().isNegative()).isTrue();
        assertThat(result.oomRisk()).isEqualTo(OomRisk.HIGH);
        assertThat(result.isOom()).isTrue();
    }

    @Test
    @DisplayName("Reducing to 50 threads on 512Mi recovers a healthy positive heap (OK)")
    void reducedThreadsOn512MiIsHealthy() {
        MemoryCalculatorInputs in = MemoryCalculatorInputs
                .withDefaults(MemorySize.parse("512Mi"), CLASS_COUNT)
                .withThreadCount(50);

        HeapCalculation result = MemoryCalculator.calculate(in);

        // total 536_870_912 - nonHeap 415_572_800 = 121_298_112  (~115 MiB)
        assertThat(result.computedHeap().bytes()).isEqualTo(121_298_112L);
        assertThat(result.oomRisk()).isEqualTo(OomRisk.OK);
    }

    @Test
    @DisplayName("Breakdown sums back to the total memory limit")
    void breakdownIsConsistent() {
        MemoryCalculatorInputs in = MemoryCalculatorInputs.withDefaults(MemorySize.parse("1Gi"), CLASS_COUNT);

        MemoryBreakdown b = MemoryCalculator.calculate(in).breakdown();

        long reconstructed = b.nonHeapTotal().bytes() + b.heap().bytes();
        assertThat(reconstructed).isEqualTo(in.totalMemory().bytes());
    }

    @Test
    @DisplayName("Metaspace follows 5800 * classes + 14MB")
    void metaspaceFormula() {
        assertThat(MemoryCalculator.estimateMetaspace(15_000).bytes()).isEqualTo(101_000_000L);
        assertThat(MemoryCalculator.estimateMetaspace(0).bytes()).isEqualTo(14_000_000L);
    }

    @Test
    @DisplayName("1Gi with default threads leaves a comfortable heap (OK)")
    void oneGibIsComfortable() {
        MemoryCalculatorInputs in = MemoryCalculatorInputs.withDefaults(MemorySize.parse("1Gi"), CLASS_COUNT);

        HeapCalculation result = MemoryCalculator.calculate(in);

        assertThat(result.computedHeap().isNegative()).isFalse();
        assertThat(result.oomRisk()).isEqualTo(OomRisk.OK);
    }
}
