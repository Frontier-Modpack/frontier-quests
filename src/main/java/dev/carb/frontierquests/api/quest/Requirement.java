package dev.carb.frontierquests.api.quest;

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
