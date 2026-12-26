package dev.carb.frontierquests.api.quest;

import java.util.List;
import dev.carb.frontierquests.quest.QuestBook;

/** Everything wrong with the loaded quests; kept with the {@link QuestBook} for {@code /fq validate}. */
public record ValidationReport(List<ValidationIssue> issues) {
    public static final ValidationReport EMPTY = new ValidationReport(List.of());

    public ValidationReport {
        issues = List.copyOf(issues);
    }

    public List<ValidationIssue> errors() {
        return issues.stream().filter(i -> i.severity() == ValidationIssue.Severity.ERROR).toList();
    }

    public List<ValidationIssue> warnings() {
        return issues.stream().filter(i -> i.severity() == ValidationIssue.Severity.WARN).toList();
    }

    public boolean isClean() {
        return issues.isEmpty();
    }

    /** Whether some issue about this quest (or file) contains the text; for tests. */
    public boolean has(String where, String messagePart) {
        return issues.stream().anyMatch(i -> i.where().contains(where) && i.message().contains(messagePart));
    }
}
