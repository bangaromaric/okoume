package ga.banga.okoume.core.memory;

/**
 * Memory units, distinguishing decimal (SI) from binary (IEC) multiples.
 *
 * <p>This distinction matters on Cloud Run: {@code 512Mi} means 512&nbsp;&times;&nbsp;2^20 bytes,
 * while {@code 512M} means 512&nbsp;&times;&nbsp;10^6 bytes. The JVM and the Paketo memory
 * calculator, by contrast, treat {@code K/M/G} suffixes as binary multiples — so callers must be
 * explicit about which convention they mean.
 */
public enum MemoryUnit {

    BYTES("", 1L),
    KILO("K", 1_000L),
    KIBI("Ki", 1L << 10),
    MEGA("M", 1_000_000L),
    MEBI("Mi", 1L << 20),
    GIGA("G", 1_000_000_000L),
    GIBI("Gi", 1L << 30);

    private final String suffix;
    private final long bytes;

    MemoryUnit(String suffix, long bytes) {
        this.suffix = suffix;
        this.bytes = bytes;
    }

    /** Bytes per one unit. */
    public long bytesPerUnit() {
        return bytes;
    }

    public String suffix() {
        return suffix;
    }
}
