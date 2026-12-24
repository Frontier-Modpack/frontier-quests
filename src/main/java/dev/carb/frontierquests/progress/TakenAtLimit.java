package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import dev.carb.frontierquests.api.quest.QuestStatus;

public final class TakenAtLimit {
    private static final Map<ResourceLocation, Integer> LIMITS = new ConcurrentHashMap<>();

    private TakenAtLimit() {}

    public static void set(ResourceLocation block, int max) {
        if (max <= 0)
            LIMITS.remove(block);
        else
            LIMITS.put(block, max);
    }

    public static OptionalInt of(ResourceLocation block) {
        Integer max = LIMITS.get(block);
        return max == null ? OptionalInt.empty() : OptionalInt.of(max);
    }

    public static List<Quest> active(ServerPlayer player, ResourceLocation block) {
        List<Quest> out = new ArrayList<>();
        for (Quest quest : Quests.book().acceptedAt(block))
            if (QuestStates.status(player, quest) == QuestStatus.ACTIVE)
                out.add(quest);
        return out;
    }

    public static boolean hasRoom(ServerPlayer player, ResourceLocation block) {
        OptionalInt max = of(block);
        return max.isEmpty() || active(player, block).size() < max.getAsInt();
    }

    static boolean full(ServerPlayer player, Quest quest) {
        return quest.acceptAt().isPresent() && !hasRoom(player, quest.acceptAt().get());
    }
}
