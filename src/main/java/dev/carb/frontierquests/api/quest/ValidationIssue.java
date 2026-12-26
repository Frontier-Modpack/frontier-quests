package dev.carb.frontierquests.api.quest;

/**
 * A problem found while loading or validating the quests.
 *
 * @param where a quest id, or a file and position for a quest that failed to parse
 */
public record ValidationIssue(Severity severity, String where, String message) {
    public enum Severity {
        /** The quest (or the line) cannot work as written. */
        ERROR,
        /** Suspicious, but it may be intended. */
        WARN
    }

    public static ValidationIssue error(String where, String message) {
        return new ValidationIssue(Severity.ERROR, where, message);
    }

    public static ValidationIssue warn(String where, String message) {
        return new ValidationIssue(Severity.WARN, where, message);
    }

    @Override
    public String toString() {
        return severity + " " + where + ": " + message;
    }
}
