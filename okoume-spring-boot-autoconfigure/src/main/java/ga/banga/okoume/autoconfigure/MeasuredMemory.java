package ga.banga.okoume.autoconfigure;

import ga.banga.okoume.core.memory.MemorySize;

/**
 * The real, measured memory state of the running JVM and its container — read from JMX and cgroup,
 * never computed. These are the values Okoumé can state with certainty.
 *
 * @param cgroupLimit         container memory limit (cgroup), or best-effort fallback
 * @param maxHeap             configured max heap ({@code -Xmx} as seen by the runtime)
 * @param maxMetaspace        configured max metaspace, or {@code null} if unconstrained/unavailable
 * @param reservedCodeCache   configured reserved code cache, or {@code null} if unavailable
 * @param threadStackSize     configured per-thread stack size, or {@code null} if unavailable
 * @param liveThreadCount     threads currently alive
 * @param loadedClassCount    classes currently loaded
 * @param source              human description of where these values came from
 */
public record MeasuredMemory(
        MemorySize cgroupLimit,
        MemorySize maxHeap,
        MemorySize maxMetaspace,
        MemorySize reservedCodeCache,
        MemorySize threadStackSize,
        int liveThreadCount,
        long loadedClassCount,
        String source) {

    static String fmt(MemorySize size) {
        return size == null ? "unavailable" : size.format();
    }
}
