package ga.banga.okoume.core.memory;

/**
 * Result of a memory calculation: the full breakdown, the derived heap, and the OOM risk.
 *
 * @param breakdown    the per-region split
 * @param computedHeap the heap remainder (may be negative — see {@link MemorySize})
 * @param oomRisk      qualitative risk classification
 */
public record HeapCalculation(
        MemoryBreakdown breakdown,
        MemorySize computedHeap,
        OomRisk oomRisk) {

    public boolean isOom() {
        return oomRisk == OomRisk.HIGH;
    }
}
