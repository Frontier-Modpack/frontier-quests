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

/**
 * How many quests taken at one block ({@code accept_at}) a player may have under way at once. The mod that owns the
 * block sets the limit once at start ({@link #set}); a block with no limit
 * lets the player take everything it offers, as the day's parcels do.
 * <p>
 * Only accepting is held back ({@link QuestStates#accept} answers {@code SERIES_FULL}): the block still lists all its
 * open quests, the quests already under way stay valid however many they are (a world where more were taken before the
 * limit keeps them), and closing and paying stay with each quest's giver. Nothing is saved: the count is the quests of
 * the block that are ACTIVE for the player now.
 */
public final class TakenAtLimit {
    private static final Map<ResourceLocation, Integer> LIMITS = new ConcurrentHashMap<>();

    private TakenAtLimit() {}

    /** At most {@code max} quests of this block under way at once for each player; {@code max} &lt;= 0 removes the limit. */
    public static void set(ResourceLocation block, int max) {
        if (max <= 0)
            LIMITS.remove(block);
        else
            LIMITS.put(block, max);
    }

    /** The limit of the block, if it has one. */
    public static OptionalInt of(ResourceLocation block) {
        Integer max = LIMITS.get(block);
        return max == null ? OptionalInt.empty() : OptionalInt.of(max);
    }

    /** The quests of this block the player has under way now, in book order. */
    public static List<Quest> active(ServerPlayer player, ResourceLocation block) {
        List<Quest> out = new ArrayList<>();
        for (Quest quest : Quests.book().acceptedAt(block))
            if (QuestStates.status(player, quest) == QuestStatus.ACTIVE)
                out.add(quest);
        return out;
    }

    /** Whether the player may take one more quest at this block (always true for a block with no limit). */
    public static boolean hasRoom(ServerPlayer player, ResourceLocation block) {
        OptionalInt max = of(block);
        return max.isEmpty() || active(player, block).size() < max.getAsInt();
    }

    /** Whether taking this quest would go past the limit of the block it is taken at. */
    static boolean full(ServerPlayer player, Quest quest) {
        return quest.acceptAt().isPresent() && !hasRoom(player, quest.acceptAt().get());
    }
}
