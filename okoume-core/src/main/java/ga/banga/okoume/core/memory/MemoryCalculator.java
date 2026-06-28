package ga.banga.okoume.core.memory;

/**
 * Reimplements the Paketo / Cloud Foundry {@code java-buildpack-memory-calculator} formula.
 *
 * <p>The heap is computed as a <em>remainder</em>:
 * <pre>
 *   heap = total
 *        - headroom
 *        - directMemory
 *        - metaspace            (= 5800 * loadedClassCount + 14_000_000)
 *        - reservedCodeCache
 *        - threadCount * threadStackSize
 * </pre>
 *
 * <p>The result is byte-for-byte comparable with the flags the buildpack bakes into a Cloud Run
 * image — that equivalence is asserted by the opt-in buildpack-validation integration test.
 */
public final class MemoryCalculator {

    /** Bytes of metaspace budgeted per loaded class (Paketo constant). */
    static final long METASPACE_BYTES_PER_CLASS = 5_800L;

    /** Fixed metaspace overhead added on top of the per-class budget (Paketo constant). */
    static final long METASPACE_OVERHEAD_BYTES = 14_000_000L;

    private MemoryCalculator() {
    }

    public static HeapCalculation calculate(MemoryCalculatorInputs in) {
        MemorySize headroom = new MemorySize(
                Math.round(in.totalMemory().bytes() * (in.headroomPercent() / 100.0)));
        MemorySize metaspace = estimateMetaspace(in.loadedClassCount());
        MemorySize threadStacks = new MemorySize(
                (long) in.threadCount() * in.threadStackSize().bytes());

        long nonHeap = headroom.bytes()
                + in.directMemory().bytes()
                + metaspace.bytes()
                + in.reservedCodeCache().bytes()
                + threadStacks.bytes();

        MemorySize heap = new MemorySize(in.totalMemory().bytes() - nonHeap);

        MemoryBreakdown breakdown = new MemoryBreakdown(
                headroom, in.directMemory(), metaspace, in.reservedCodeCache(), threadStacks, heap);

        return new HeapCalculation(breakdown, heap, OomRisk.classify(heap.bytes(), in.totalMemory().bytes()));
    }

    /** Metaspace estimate from the loaded class count, per the Paketo model. */
    public static MemorySize estimateMetaspace(long loadedClassCount) {
        return new MemorySize(METASPACE_BYTES_PER_CLASS * loadedClassCount + METASPACE_OVERHEAD_BYTES);
    }
}
