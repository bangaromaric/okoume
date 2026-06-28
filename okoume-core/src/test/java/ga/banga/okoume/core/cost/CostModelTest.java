package ga.banga.okoume.core.cost;

import ga.banga.okoume.core.memory.MemorySize;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CostModelTest {

    private static final Pricing PRICING = Pricing.cloudRun2026();

    private static CostInputs scaleToZero(String memory) {
        return new CostInputs(MemorySize.parse(memory), 1.0, 2_000_000L, 200L,
                0, 1, BillingMode.alwaysAllocated());
    }

    @Test
    @DisplayName("Scale-to-zero low traffic: memory is fully absorbed by the free tier; CPU dominates")
    void memoryIsFreeAndCpuDominatesAtLowTraffic() {
        CostEstimate e = CostModel.estimate(scaleToZero("512Mi"), PRICING);

        assertThat(e.memoryUsd()).isZero();
        assertThat(e.dominantDriver()).isEqualTo(CostDriver.CPU);
        assertThat(e.totalUsd()).isCloseTo(5.28, org.assertj.core.data.Offset.offset(0.01));
    }

    @Test
    @DisplayName("Rightsizing RAM at low traffic saves a negligible amount (the counter-intuitive insight)")
    void rightsizingRamSavesAlmostNothingAtLowTraffic() {
        double at1Gi = CostModel.estimate(scaleToZero("1Gi"), PRICING).totalUsd();
        double at512Mi = CostModel.estimate(scaleToZero("512Mi"), PRICING).totalUsd();

        // ~$0.10/month: practically nothing — the bill is driven by CPU, not memory.
        assertThat(at1Gi - at512Mi).isLessThan(0.20);
        assertThat(CostModel.estimate(scaleToZero("512Mi"), PRICING).memoryUsd()).isZero();
    }

    @Test
    @DisplayName("min-instances=1 (always-on): CPU dominates the bill (>90% of cost pressure)")
    void cpuDominatesWhenAlwaysOn() {
        CostInputs alwaysOn = new CostInputs(MemorySize.parse("512Mi"), 1.0, 2_000_000L, 200L,
                1, 1, BillingMode.alwaysAllocated());

        CostEstimate e = CostModel.estimate(alwaysOn, PRICING);

        assertThat(e.dominantDriver()).isEqualTo(CostDriver.CPU);
        assertThat(e.dominantSharePercent()).isGreaterThan(90.0);
    }

    @Test
    @DisplayName("Cost converts to FCFA at the configured rate")
    void convertsToFcfa() {
        CostEstimate e = CostModel.estimate(scaleToZero("512Mi"), PRICING);

        Money fcfa = e.totalIn(Currency.XAF);

        assertThat(fcfa.currency()).isEqualTo(Currency.XAF);
        assertThat(fcfa.amount().intValue()).isEqualTo(3168); // 5.28 USD * 600
    }
}
