package ga.banga.okoume.autoconfigure;

import ga.banga.okoume.core.advice.RightsizingAdvisor;
import ga.banga.okoume.core.advice.Suggestion;
import ga.banga.okoume.core.cost.BillingMode;
import ga.banga.okoume.core.cost.CostEstimate;
import ga.banga.okoume.core.cost.CostInputs;
import ga.banga.okoume.core.cost.CostModel;
import ga.banga.okoume.core.cost.Currency;
import ga.banga.okoume.core.cost.Pricing;
import ga.banga.okoume.core.memory.HeapCalculation;
import ga.banga.okoume.core.memory.MemoryCalculator;
import ga.banga.okoume.core.memory.MemoryCalculatorInputs;
import org.springframework.beans.factory.ObjectProvider;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Assembles the {@link RightsizingReport} from the measured runtime state and the pure-Java engine.
 * Shared by the actuator endpoint and the startup logger so both speak with one voice.
 *
 * <p>Contains no arithmetic of its own: it reads (via {@link MeasuredMemoryReader}) and delegates
 * every number to {@code okoume-core}.
 */
public class RightsizingService {

    private final MeasuredMemoryReader reader;
    private final OkoumeProperties properties;
    private final ObjectProvider<MemoryObserver> observers;

    public RightsizingService(MeasuredMemoryReader reader, OkoumeProperties properties,
                              ObjectProvider<MemoryObserver> observers) {
        this.reader = reader;
        this.properties = properties;
        this.observers = observers;
    }

    public RightsizingReport report() {
        MeasuredMemory measured = reader.read();

        // What-if: the buildpack default sizing (250 threads) at the measured memory limit.
        MemoryCalculatorInputs inputs =
                MemoryCalculatorInputs.withDefaults(measured.cgroupLimit(), measured.loadedClassCount());
        HeapCalculation heap = MemoryCalculator.calculate(inputs);
        Suggestion suggestion = RightsizingAdvisor.advise(inputs, heap);

        CostEstimate cost = estimateCost(measured);
        Currency currency = properties.getCost().getCurrency();

        return new RightsizingReport(
                measuredView(measured),
                new RightsizingReport.Estimated(whatIfView(measured, heap, suggestion), costView(cost, currency)),
                resolveObserved(),
                new RightsizingReport.SuggestionView(suggestion.action().name(), suggestion.options()),
                assumptions(measured),
                confidence());
    }

    /** Uses the Cloud Monitoring observer when present (Phase 2), else a placeholder. */
    private RightsizingReport.Observed resolveObserved() {
        MemoryObserver observer = observers.getIfAvailable();
        if (observer != null) {
            return observer.observe();
        }
        return new RightsizingReport.Observed(null, "set okoume.observe.service for live p99 (Phase 2)");
    }

    private CostEstimate estimateCost(MeasuredMemory measured) {
        OkoumeProperties.Cost c = properties.getCost();
        CostInputs inputs = new CostInputs(
                measured.cgroupLimit(),
                c.getVCpu(),
                c.getRequestsPerMonth(),
                c.getAvgDurationMs(),
                c.getMinInstances(),
                c.getConcurrency(),
                BillingMode.alwaysAllocated());
        Pricing pricing = c.getRegionTier() == 1 ? Pricing.cloudRun2026() : Pricing.cloudRun2026RequestBased();
        return CostModel.estimate(inputs, pricing);
    }

    private static RightsizingReport.Measured measuredView(MeasuredMemory m) {
        return new RightsizingReport.Measured(
                MeasuredMemory.fmt(m.cgroupLimit()),
                MeasuredMemory.fmt(m.maxHeap()),
                MeasuredMemory.fmt(m.maxMetaspace()),
                MeasuredMemory.fmt(m.reservedCodeCache()),
                MeasuredMemory.fmt(m.threadStackSize()),
                m.liveThreadCount(),
                m.loadedClassCount(),
                m.source());
    }

    private static RightsizingReport.WhatIf whatIfView(MeasuredMemory m, HeapCalculation heap, Suggestion s) {
        return new RightsizingReport.WhatIf(
                m.cgroupLimit().format(),
                MemoryCalculatorInputs.DEFAULT_THREAD_COUNT,
                heap.breakdown().metaspace().format(),
                heap.breakdown().nonHeapTotal().format(),
                heap.computedHeap().format(),
                heap.oomRisk().name(),
                s.projectedHeapAfterFix().format());
    }

    private static RightsizingReport.CostView costView(CostEstimate cost, Currency currency) {
        Map<String, Double> breakdown = new LinkedHashMap<>();
        cost.shares().forEach((driver, share) ->
                breakdown.put(driver.name().toLowerCase(), round2(share)));
        return new RightsizingReport.CostView(
                currency.name(),
                cost.totalIn(currency).amount().longValue(),
                cost.dominantDriver().name(),
                breakdown);
    }

    private static List<String> assumptions(MeasuredMemory m) {
        return List.of(
                "threadCount=250 (buildpack default, NOT measured; live threads=" + m.liveThreadCount() + ")",
                "metaspace = 5800 x loadedClassCount + 14MB",
                "cost: CPU always-allocated billing, concurrency from config",
                "traffic profile from okoume.cost.* (not pulled from Monitoring)");
    }

    private static Map<String, String> confidence() {
        Map<String, String> c = new LinkedHashMap<>();
        c.put("measured", "exact");
        c.put("whatIf", "directional (+/- metaspace, +/- threads)");
        c.put("cost", "order-of-magnitude; dominant driver robust, exact amount soft");
        return c;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
