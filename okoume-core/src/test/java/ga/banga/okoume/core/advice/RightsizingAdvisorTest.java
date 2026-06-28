package ga.banga.okoume.core.advice;

import ga.banga.okoume.core.memory.HeapCalculation;
import ga.banga.okoume.core.memory.MemoryCalculator;
import ga.banga.okoume.core.memory.MemoryCalculatorInputs;
import ga.banga.okoume.core.memory.MemorySize;
import ga.banga.okoume.core.memory.OomRisk;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RightsizingAdvisorTest {

    private static final long CLASS_COUNT = 15_000;

    @Test
    @DisplayName("OOM at 512Mi: advises reducing threads or raising memory, with a healthy projected heap")
    void advisesFixForOom() {
        MemoryCalculatorInputs in = MemoryCalculatorInputs.withDefaults(MemorySize.parse("512Mi"), CLASS_COUNT);
        HeapCalculation result = MemoryCalculator.calculate(in);

        Suggestion s = RightsizingAdvisor.advise(in, result);

        assertThat(s.action()).isEqualTo(SuggestionAction.REDUCE_THREADS_OR_INCREASE_MEMORY);
        assertThat(s.options()).hasSize(2);
        assertThat(s.options()).anyMatch(o -> o.startsWith("server.tomcat.threads.max="));
        assertThat(s.options()).contains("memory=1.0Gi");
        assertThat(s.projectedHeapAfterFix().bytes()).isPositive();

        // The recommended thread count genuinely yields a healthy heap.
        int recommended = Integer.parseInt(s.options().getFirst().split("=")[1]);
        HeapCalculation fixed = MemoryCalculator.calculate(in.withThreadCount(recommended));
        assertThat(fixed.oomRisk()).isEqualTo(OomRisk.OK);
    }

    @Test
    @DisplayName("Healthy sizing produces an OK suggestion with no options")
    void okWhenHealthy() {
        MemoryCalculatorInputs in = MemoryCalculatorInputs
                .withDefaults(MemorySize.parse("1Gi"), CLASS_COUNT)
                .withThreadCount(50);
        HeapCalculation result = MemoryCalculator.calculate(in);

        Suggestion s = RightsizingAdvisor.advise(in, result);

        assertThat(s.action()).isEqualTo(SuggestionAction.OK);
        assertThat(s.options()).isEmpty();
    }
}
