package ga.banga.okoume.autoconfigure;

import ga.banga.okoume.core.memory.MemorySize;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Resolves the container memory limit, preferring the cgroup view (what Cloud Run actually enforces)
 * over the JVM heap setting.
 *
 * <p>Lookup order: cgroup v2 ({@code /sys/fs/cgroup/memory.max}) → cgroup v1
 * ({@code /sys/fs/cgroup/memory/memory.limit_in_bytes}) → the platform
 * {@code OperatingSystemMXBean} total memory (e.g. local dev on Windows/macOS).
 *
 * <p>Never derive the limit from {@code Runtime.maxMemory()} — that is {@code -Xmx}, not the
 * container ceiling.
 */
public class CgroupMemoryLimitReader {

    private static final Path CGROUP_V2 = Path.of("/sys/fs/cgroup/memory.max");
    private static final Path CGROUP_V1 = Path.of("/sys/fs/cgroup/memory/memory.limit_in_bytes");

    /** cgroup v1 "unlimited" is a huge sentinel; treat anything this large as unset. */
    private static final long UNLIMITED_THRESHOLD = 1L << 60;

    /** Result of a limit lookup, including which source answered. */
    public record Result(MemorySize limit, String source) {
    }

    public Result read() {
        Long v2 = readCgroupFile(CGROUP_V2);
        if (v2 != null) {
            return new Result(new MemorySize(v2), "cgroup v2 (/sys/fs/cgroup/memory.max)");
        }
        Long v1 = readCgroupFile(CGROUP_V1);
        if (v1 != null) {
            return new Result(new MemorySize(v1), "cgroup v1 (memory.limit_in_bytes)");
        }
        long osTotal = osTotalMemory();
        return new Result(new MemorySize(osTotal), "OperatingSystemMXBean (no cgroup limit found)");
    }

    private static Long readCgroupFile(Path path) {
        try {
            if (!Files.isReadable(path)) {
                return null;
            }
            String content = Files.readString(path).trim();
            if (content.isEmpty() || content.equals("max")) {
                return null; // unlimited
            }
            long value = Long.parseLong(content);
            return value >= UNLIMITED_THRESHOLD ? null : value;
        } catch (RuntimeException | java.io.IOException e) {
            return null;
        }
    }

    private static long osTotalMemory() {
        java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
        if (bean instanceof com.sun.management.OperatingSystemMXBean sun) {
            return sun.getTotalMemorySize();
        }
        return Runtime.getRuntime().maxMemory();
    }
}
