package dev.carb.frontierquests.api.quest;

public record ValidationIssue(Severity severity, String where, String message) {
    public enum Severity {
        ERROR,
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
