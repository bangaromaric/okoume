package ga.banga.okoume.core.advice;

import ga.banga.okoume.core.memory.MemorySize;

import java.util.List;

/**
 * A concrete, actionable remediation for a memory sizing.
 *
 * @param action               the kind of fix
 * @param options              copy-pasteable settings (e.g. {@code server.tomcat.threads.max=50})
 * @param projectedHeapAfterFix the heap the app would get if the first option is applied
 */
public record Suggestion(
        SuggestionAction action,
        List<String> options,
        MemorySize projectedHeapAfterFix) {

    public Suggestion {
        options = List.copyOf(options);
    }

    public static Suggestion ok(MemorySize currentHeap) {
        return new Suggestion(SuggestionAction.OK, List.of(), currentHeap);
    }
}
