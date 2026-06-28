package ga.banga.okoume.core.memory;

/**
 * Inputs to the JVM memory calculation, mirroring the Paketo / Cloud Foundry
 * {@code java-buildpack-memory-calculator} model.
 *
 * <p>Metaspace is intentionally <em>not</em> a field: it is derived from {@code loadedClassCount}
 * by the calculator (see {@link MemoryCalculator#estimateMetaspace(long)}).
 *
 * @param totalMemory       the container memory limit (cgroup)
 * @param headroomPercent   percentage of total left unallocated (Paketo default: 0)
 * @param directMemory      max direct memory (Paketo default: 10Mi)
 * @param loadedClassCount  number of loaded classes (drives metaspace)
 * @param threadCount       number of threads to budget stacks for (Paketo default: 250)
 * @param threadStackSize   per-thread stack size (Paketo default: 1Mi)
 * @param reservedCodeCache reserved code cache (Paketo default: 240Mi)
 */
public record MemoryCalculatorInputs(
        MemorySize totalMemory,
        int headroomPercent,
        MemorySize directMemory,
        long loadedClassCount,
        int threadCount,
        MemorySize threadStackSize,
        MemorySize reservedCodeCache) {

    /** Paketo defaults. */
    public static final MemorySize DEFAULT_DIRECT_MEMORY = MemorySize.ofMebi(10);
    public static final MemorySize DEFAULT_THREAD_STACK = MemorySize.ofMebi(1);
    public static final MemorySize DEFAULT_CODE_CACHE = MemorySize.ofMebi(240);
    public static final int DEFAULT_THREAD_COUNT = 250;
    public static final int DEFAULT_HEADROOM_PERCENT = 0;

    public MemoryCalculatorInputs {
        if (totalMemory == null || directMemory == null || threadStackSize == null
                || reservedCodeCache == null) {
            throw new IllegalArgumentException("memory sizes must not be null");
        }
        if (headroomPercent < 0 || headroomPercent > 100) {
            throw new IllegalArgumentException("headroomPercent must be in [0,100]");
        }
        if (loadedClassCount < 0 || threadCount < 0) {
            throw new IllegalArgumentException("counts must not be negative");
        }
    }

    /**
     * Builds inputs using the Paketo defaults for everything except the two values that genuinely
     * vary per application: the container limit and the loaded class count.
     */
    public static MemoryCalculatorInputs withDefaults(MemorySize totalMemory, long loadedClassCount) {
        return new MemoryCalculatorInputs(
                totalMemory,
                DEFAULT_HEADROOM_PERCENT,
                DEFAULT_DIRECT_MEMORY,
                loadedClassCount,
                DEFAULT_THREAD_COUNT,
                DEFAULT_THREAD_STACK,
                DEFAULT_CODE_CACHE);
    }

    /** Returns a copy with a different thread count (used by the advisor's what-if search). */
    public MemoryCalculatorInputs withThreadCount(int newThreadCount) {
        return new MemoryCalculatorInputs(totalMemory, headroomPercent, directMemory,
                loadedClassCount, newThreadCount, threadStackSize, reservedCodeCache);
    }

    /** Returns a copy with a different total memory limit. */
    public MemoryCalculatorInputs withTotalMemory(MemorySize newTotal) {
        return new MemoryCalculatorInputs(newTotal, headroomPercent, directMemory,
                loadedClassCount, threadCount, threadStackSize, reservedCodeCache);
    }
}
