package ga.banga.okoume.autoconfigure;

import com.sun.management.HotSpotDiagnosticMXBean;
import ga.banga.okoume.core.memory.MemorySize;

import java.lang.management.ManagementFactory;

/**
 * Reads the JVM's real memory configuration via JMX, plus the container limit via
 * {@link CgroupMemoryLimitReader}. Everything here is measured, not estimated.
 *
 * <p>{@link HotSpotDiagnosticMXBean} is HotSpot-only (absent on GraalVM native images); when it is
 * unavailable the affected fields degrade to {@code null} and the rest of the report still works.
 */
public class MeasuredMemoryReader {

    private final CgroupMemoryLimitReader cgroupReader;

    public MeasuredMemoryReader(CgroupMemoryLimitReader cgroupReader) {
        this.cgroupReader = cgroupReader;
    }

    public MeasuredMemory read() {
        CgroupMemoryLimitReader.Result limit = cgroupReader.read();

        MemorySize maxHeap = new MemorySize(Runtime.getRuntime().maxMemory());

        MemorySize maxMetaspace = null;
        MemorySize reservedCodeCache = null;
        MemorySize threadStack = null;
        String hotspotNote = "JMX + " + limit.source();

        HotSpotDiagnosticMXBean hotspot = hotSpotBean();
        if (hotspot != null) {
            maxMetaspace = bytesOption(hotspot, "MaxMetaspaceSize");   // 0 => unconstrained => null
            reservedCodeCache = bytesOption(hotspot, "ReservedCodeCacheSize");
            threadStack = kilobytesOption(hotspot, "ThreadStackSize"); // VMOption value is in KB
        } else {
            hotspotNote = "JMX (HotSpot diagnostics unavailable) + " + limit.source();
        }

        int liveThreads = ManagementFactory.getThreadMXBean().getThreadCount();
        long loadedClasses = ManagementFactory.getClassLoadingMXBean().getLoadedClassCount();

        return new MeasuredMemory(limit.limit(), maxHeap, maxMetaspace, reservedCodeCache,
                threadStack, liveThreads, loadedClasses, hotspotNote);
    }

    private static HotSpotDiagnosticMXBean hotSpotBean() {
        try {
            return ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
        } catch (RuntimeException | Error e) {
            return null;
        }
    }

    /** Reads a VMOption whose value is a byte count; {@code 0} (unconstrained) maps to {@code null}. */
    private static MemorySize bytesOption(HotSpotDiagnosticMXBean hotspot, String name) {
        Long value = longOption(hotspot, name);
        if (value == null || value <= 0) {
            return null;
        }
        return new MemorySize(value);
    }

    /** Reads a VMOption whose value is expressed in kilobytes (e.g. {@code ThreadStackSize}). */
    private static MemorySize kilobytesOption(HotSpotDiagnosticMXBean hotspot, String name) {
        Long value = longOption(hotspot, name);
        if (value == null || value <= 0) {
            return null;
        }
        return new MemorySize(value * 1024L);
    }

    private static Long longOption(HotSpotDiagnosticMXBean hotspot, String name) {
        try {
            return Long.parseLong(hotspot.getVMOption(name).getValue());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
