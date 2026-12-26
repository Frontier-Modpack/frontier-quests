package dev.carb.frontierquests.api.quest;

/**
 * What a quest asks of another quest before it is offered: it completed ({@code mail/first_letter}), one of its tasks
 * completed ({@code mail/first_letter#0} is its first task), or it was taken ({@code mail/special_delivery@active}:
 * accepted and still under way, or already completed).
 */
public record Requirement(String questId, int task, boolean taken) {
    private static final String TAKEN_SUFFIX = "@active";

    public static Requirement parse(String value) {
        if (value.endsWith(TAKEN_SUFFIX))
            return new Requirement(value.substring(0, value.length() - TAKEN_SUFFIX.length()), -1, true);
        int split = value.indexOf('#');
        if (split < 0)
            return new Requirement(value, -1, false);
        int task = Integer.parseInt(value.substring(split + 1));
        if (task < 0)
            throw new IllegalArgumentException("negative task index");
        return new Requirement(value.substring(0, split), task, false);
    }
}
