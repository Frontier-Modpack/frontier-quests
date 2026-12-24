package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.Requirement;
import dev.carb.frontierquests.quest.QuestBook;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class SideLimit {
    private static volatile int max;
    private static volatile int perGiver;

    private SideLimit() {}

    public static void set(int limit) {
        max = Math.max(0, limit);
    }

    public static int max() {
        return max;
    }

    public static void setPerGiver(int limit) {
        perGiver = Math.max(0, limit);
    }

    public static int perGiver() {
        return perGiver;
    }

    static boolean sideKind(Quest quest) {
        return QuestAvailability.givenByNpc(quest) && !quest.isRepeatable() && !quest.event() && !quest.acceptedAtBlock()
                && !quest.collection() && !quest.together() && !partOfAnother(quest);
    }

    static boolean partOfAnother(Quest quest) {
        for (String requirement : quest.allRequirements())
            try {
                if (Requirement.parse(requirement).taken())
                    return true;
            } catch (IllegalArgumentException e) {
            }
        return false;
    }

    static boolean counts(Quest quest, boolean mission, boolean beyond) {
        return !mission && !(beyond && quest.main()) && sideKind(quest);
    }

    public static int count(QuestBook book, QuestProgress prog, UUID player, boolean beyond) {
        int n = 0;
        for (int each : countByGiver(book, prog, player, beyond).values())
            n += each;
        return n;
    }

    static Map<String, Integer> countByGiver(QuestBook book, QuestProgress prog, UUID player, boolean beyond) {
        OwnerData data = prog.owner(player);
        if (data == null)
            return Map.of();
        Map<String, Integer> byGiver = new HashMap<>();
        for (Map.Entry<String, QuestState> entry : data.quests.entrySet()) {
            if (!entry.getValue().isActive())
                continue;
            Quest quest = book.quest(entry.getKey());
            if (quest != null && counts(quest, entry.getValue().mission(), beyond))
                byGiver.merge(quest.giver().orElse(""), 1, Integer::sum);
        }
        return byGiver;
    }
}
