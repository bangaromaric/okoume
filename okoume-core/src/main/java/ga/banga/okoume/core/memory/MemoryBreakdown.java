package ga.banga.okoume.core.memory;

/**
 * The non-heap memory regions the JVM reserves, plus the resulting heap.
 *
 * <p>{@code total = headroom + directMemory + metaspace + reservedCodeCache + threadStacks + heap}.
 *
 * @param headroom          unallocated safety margin
 * @param directMemory      max direct (off-heap) memory
 * @param metaspace         class metadata space (derived from the loaded class count)
 * @param reservedCodeCache JIT-compiled code cache
 * @param threadStacks      sum of all thread stacks ({@code threadCount * threadStackSize})
 * @param heap              the remainder available to the application heap (may be negative)
 */
public record MemoryBreakdown(
        MemorySize headroom,
        MemorySize directMemory,
        MemorySize metaspace,
        MemorySize reservedCodeCache,
        MemorySize threadStacks,
        MemorySize heap) {

    /** Everything that is not heap. */
    public MemorySize nonHeapTotal() {
        return new MemorySize(headroom.bytes() + directMemory.bytes() + metaspace.bytes()
                + reservedCodeCache.bytes() + threadStacks.bytes());
    }
}
