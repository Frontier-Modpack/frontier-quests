package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.task.CheckmarkTask;
import dev.carb.frontierquests.api.task.TradeTask;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;

/** World-state and transaction hooks shared with other mods (regions, trades, checkmarks). */
public final class WorldActionTasks {
    private static RegionProvider regions = (player, id) -> false;

    private WorldActionTasks() {}

    /** Core supplies its saved-region lookup during mod initialization. */
    public static void setRegionProvider(RegionProvider provider) {
        regions = provider == null ? (player, id) -> false : provider;
    }

    public static RegionProvider regionProvider() {
        return regions;
    }

    /** Current value of a region state task. StateTasks reads this on acceptance and its normal state refresh. */
    public static long regionValue(ServerPlayer player, String regionId) {
        return regions.contains(player, regionId) ? 1 : 0;
    }

    @FunctionalInterface
    public interface RegionProvider {
        boolean contains(ServerPlayer player, String regionId);
    }

    /** A successful completed merchant transaction. {@code selling} is from the player's point of view. */
    public static void traded(ServerPlayer player, String shop, ItemStack item, int count, boolean selling) {
        if (player == null || player instanceof FakePlayer || count <= 0 || item.isEmpty())
            return;
        var type = selling ? TradeTask.SELL : TradeTask.BUY;
        QuestRuntime.hit(player, type, def -> def instanceof TradeTask task
                && task.selling() == selling
                && task.shop().map(expected -> Objects.equals(shop, expected)).orElse(true)
                && task.item().matches(item), count);
    }

    /** Processes a journal checkmark after validating the authoritative quest and task state. */
    public static boolean checkmark(ServerPlayer player, String questId, int taskIndex) {
        Quest quest = Quests.book().quest(questId);
        if (quest == null || taskIndex < 0 || taskIndex >= quest.tasks().size()
                || !(quest.tasks().get(taskIndex).def() instanceof CheckmarkTask)
                || QuestStates.status(player, questId) != QuestStatus.ACTIVE)
            return false;
        UUID owner = player.getUUID();
        if (!QuestStates.taskOpen(player.server, owner, quest, taskIndex))
            return false;
        if (!QuestStates.addProgress(player.server, owner, quest, taskIndex, 1))
            return false;
        Settling.settle(player, owner, quest, false);
        return true;
    }
}
