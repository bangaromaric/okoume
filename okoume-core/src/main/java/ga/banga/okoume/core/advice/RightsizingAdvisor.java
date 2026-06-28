package ga.banga.okoume.core.advice;

import ga.banga.okoume.core.memory.HeapCalculation;
import ga.banga.okoume.core.memory.MemoryCalculator;
import ga.banga.okoume.core.memory.MemoryCalculatorInputs;
import ga.banga.okoume.core.memory.MemorySize;
import ga.banga.okoume.core.memory.OomRisk;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns a risky memory calculation into a concrete fix: the largest thread pool that keeps the
 * heap healthy, and/or the next memory tier up.
 *
 * <p>Because heap grows monotonically as the thread count drops, the advisor walks the thread
 * count down from its current value and stops at the first count that classifies as
 * {@link OomRisk#OK}.
 */
public final class RightsizingAdvisor {

    /** Standard Cloud Run memory tiers, ascending. */
    private static final long[] TIERS_BYTES = {
            128L << 20, 256L << 20, 512L << 20,
            1L << 30, 2L << 30, 4L << 30, 8L << 30, 16L << 30, 32L << 30
    };

    private RightsizingAdvisor() {
    }

    public static Suggestion advise(MemoryCalculatorInputs current, HeapCalculation result) {
        if (result.oomRisk() == OomRisk.OK) {
            return Suggestion.ok(result.computedHeap());
        }

        List<String> options = new ArrayList<>();
        SuggestionAction action;
        MemorySize projected = result.computedHeap();

        int healthyThreads = largestHealthyThreadCount(current);
        if (healthyThreads > 0) {
            options.add("server.tomcat.threads.max=" + healthyThreads);
            projected = MemoryCalculator.calculate(current.withThreadCount(healthyThreads)).computedHeap();
        }

        MemorySize nextTier = nextMemoryTier(current.totalMemory());
        if (nextTier != null) {
            options.add("memory=" + nextTier.format());
        }

        if (healthyThreads > 0 && nextTier != null) {
            action = SuggestionAction.REDUCE_THREADS_OR_INCREASE_MEMORY;
        } else if (healthyThreads > 0) {
            action = SuggestionAction.REDUCE_THREADS;
        } else {
            action = SuggestionAction.INCREASE_MEMORY;
        }

        return new Suggestion(action, options, projected);
    }

    /**
     * Largest thread count (≤ current) whose resulting heap is {@link OomRisk#OK}, or 0 if even a
     * single thread cannot make the heap healthy at this memory tier.
     */
    private static int largestHealthyThreadCount(MemoryCalculatorInputs current) {
        for (int t = current.threadCount(); t >= 1; t--) {
            HeapCalculation c = MemoryCalculator.calculate(current.withThreadCount(t));
            if (c.oomRisk() == OomRisk.OK) {
                return t;
            }
        }
        return 0;
    }

    private static MemorySize nextMemoryTier(MemorySize current) {
        for (long tier : TIERS_BYTES) {
            if (tier > current.bytes()) {
                return new MemorySize(tier);
            }
        }
        return null;
    }
}
