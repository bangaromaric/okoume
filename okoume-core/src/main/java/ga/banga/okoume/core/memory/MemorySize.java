package ga.banga.okoume.core.memory;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An amount of memory expressed in bytes.
 *
 * <p>Deliberately allows <em>negative</em> values: the memory calculator derives heap as a
 * remainder, and a negative heap is the very signal of an over-committed container (OOM at
 * startup). Hiding that behind a clamp would defeat the tool's purpose.
 *
 * @param bytes the size in bytes (may be negative)
 */
public record MemorySize(long bytes) implements Comparable<MemorySize> {

    private static final Pattern PATTERN =
            Pattern.compile("^\\s*(-?\\d+)\\s*([a-zA-Z]*)\\s*$");

    public static MemorySize ofBytes(long bytes) {
        return new MemorySize(bytes);
    }

    public static MemorySize ofKibi(long kibi) {
        return new MemorySize(kibi * MemoryUnit.KIBI.bytesPerUnit());
    }

    public static MemorySize ofMebi(long mebi) {
        return new MemorySize(mebi * MemoryUnit.MEBI.bytesPerUnit());
    }

    public static MemorySize ofGibi(long gibi) {
        return new MemorySize(gibi * MemoryUnit.GIBI.bytesPerUnit());
    }

    public static MemorySize ofMega(long mega) {
        return new MemorySize(mega * MemoryUnit.MEGA.bytesPerUnit());
    }

    /**
     * Parses a memory string. Recognised suffixes (case-insensitive):
     * <ul>
     *   <li>binary: {@code Ki, Mi, Gi} (optionally followed by {@code B})</li>
     *   <li>decimal: {@code K, M, G} (optionally followed by {@code B})</li>
     *   <li>none / {@code B}: raw bytes</li>
     * </ul>
     * Examples: {@code "512Mi"}, {@code "512MiB"}, {@code "240M"}, {@code "1Gi"}, {@code "1048576"}.
     */
    public static MemorySize parse(String value) {
        if (value == null) {
            throw new IllegalArgumentException("memory value must not be null");
        }
        Matcher m = PATTERN.matcher(value);
        if (!m.matches()) {
            throw new IllegalArgumentException("invalid memory value: '" + value + "'");
        }
        long amount = Long.parseLong(m.group(1));
        String suffix = m.group(2).toLowerCase(Locale.ROOT);
        if (suffix.endsWith("b")) {
            suffix = suffix.substring(0, suffix.length() - 1);
        }
        MemoryUnit unit = switch (suffix) {
            case "" -> MemoryUnit.BYTES;
            case "k" -> MemoryUnit.KILO;
            case "ki" -> MemoryUnit.KIBI;
            case "m" -> MemoryUnit.MEGA;
            case "mi" -> MemoryUnit.MEBI;
            case "g" -> MemoryUnit.GIGA;
            case "gi" -> MemoryUnit.GIBI;
            default -> throw new IllegalArgumentException("unknown memory suffix in: '" + value + "'");
        };
        return new MemorySize(amount * unit.bytesPerUnit());
    }

    public MemorySize plus(MemorySize other) {
        return new MemorySize(this.bytes + other.bytes);
    }

    public MemorySize minus(MemorySize other) {
        return new MemorySize(this.bytes - other.bytes);
    }

    public double toMebi() {
        return bytes / (double) MemoryUnit.MEBI.bytesPerUnit();
    }

    public boolean isNegative() {
        return bytes < 0;
    }

    /**
     * Human-readable rendering using binary units (the unambiguous convention).
     * Values whose magnitude is at least 1&nbsp;GiB are shown in {@code Gi} with one decimal,
     * otherwise rounded to the nearest {@code Mi}.
     */
    public String format() {
        long abs = Math.abs(bytes);
        if (abs >= MemoryUnit.GIBI.bytesPerUnit()) {
            double gi = bytes / (double) MemoryUnit.GIBI.bytesPerUnit();
            return String.format(Locale.ROOT, "%.1fGi", gi);
        }
        long mi = Math.round(toMebi());
        return mi + "Mi";
    }

    @Override
    public int compareTo(MemorySize o) {
        return Long.compare(this.bytes, o.bytes);
    }

    @Override
    public String toString() {
        return format();
    }
}
