package ga.banga.okoume.core.advice;

/**
 * The remediation the advisor recommends for a given sizing.
 */
public enum SuggestionAction {

    /** Sizing is fine; nothing to do. */
    OK,

    /** Lower the thread pool so the buildpack budgets fewer/smaller stacks, freeing heap. */
    REDUCE_THREADS,

    /** Raise the memory tier; the thread budget alone cannot make the heap healthy. */
    INCREASE_MEMORY,

    /** Either lever works; pick whichever fits operational constraints. */
    REDUCE_THREADS_OR_INCREASE_MEMORY
}
