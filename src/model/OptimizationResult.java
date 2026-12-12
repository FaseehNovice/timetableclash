package model;

import java.util.List;

/**
 * Result of an optimization run. When no clash-free timetable exists the
 * optimizer still returns a best-effort candidate and sets clashFree=false.
 */
public record OptimizationResult(
        List<TimetableCandidate> candidates,
        List<String> diagnostics,
        boolean searchBudgetReached,
        int nodesVisited,
        boolean clashFree) {
}
