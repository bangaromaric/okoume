package ga.banga.okoume.core.memory;

/**
 * Qualitative risk that the JVM heap derived from a Cloud Run memory limit is too small.
 */
public enum OomRisk {

    /** Heap is comfortable. */
    OK,

    /** Heap is positive but tight — investigate before lowering the memory tier further. */
    WARN,

    /** Heap is zero or negative — the container will fail to start / be OOM-killed. */
    HIGH;

    /** WARN below this absolute heap floor regardless of the ratio. */
    private static final long WARN_FLOOR_BYTES = 64L << 20; // 64 MiB

    /** WARN below this fraction of total memory. */
    private static final double WARN_FRACTION = 0.12;

    public static OomRisk classify(long heapBytes, long totalBytes) {
        if (heapBytes <= 0) {
            return HIGH;
        }
        if (totalBytes <= 0) {
            return WARN;
        }
        double fraction = heapBytes / (double) totalBytes;
        if (heapBytes < WARN_FLOOR_BYTES || fraction < WARN_FRACTION) {
            return WARN;
        }
        return OK;
    }
}
