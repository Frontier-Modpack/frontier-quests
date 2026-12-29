package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.net.JournalPackets;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.task.ItemTask;
import dev.carb.frontierquests.api.task.LocationTask;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.task.AdvancementTask;
import dev.carb.frontierquests.api.task.PlaceTask;
import dev.carb.frontierquests.api.task.RegionTask;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * The 10-tick step of the runtime: {@code location} tasks (only for players standing in a chunk that has one), region,
 * biome, structure, dimension and entity tasks, the statistics ({@link StatTasks}), the state starts, and the
 * recount of the items of players whose inventory may have changed. Keeps
 * which inventories to recount; in memory only, forgotten at logout and when the server stops.
 */
final class PeriodicStep {
    /** Players recount their items at most this often (ticks). */
    static final int PERIOD = 10;
    /** Every this many ticks all players with item tasks are recounted anyway (inventory changes no event announces). */
    private static final int SWEEP = 100;

    /** Players whose inventory changed by an event since the last step. */
    private static final Set<UUID> dirty = new HashSet<>();
    /** The inventory change counter of each player at the last step. */
    private static final Map<UUID, Integer> lastChanges = new HashMap<>();
    /** Every player with item tasks is recounted at the next step (the index was rebuilt). */
    private static boolean dirtyAll;

    private PeriodicStep() {}

    /** See {@link QuestRuntime#markDirty}. */
    static void markDirty(Player player) {
        if (player instanceof ServerPlayer sp && RuntimeIndex.get(sp.server).has(ItemTask.TYPE))
            dirty.add(sp.getUUID());
    }

    /** Recounts every player with item tasks at the next step. */
    static void recountAll() {
        dirtyAll = true;
    }

    static void forget(UUID player) {
        dirty.remove(player);
        lastChanges.remove(player);
    }

    static void clear() {
        dirty.clear();
        lastChanges.clear();
        dirtyAll = false;
    }

    /** See {@link QuestRuntime#tick}. */
    static void tick(MinecraftServer server, Collection<ServerPlayer> players, int tickCount) {
        ActiveTasks idx = RuntimeIndex.get(server);
        EntityTasks.tick(server, players, tickCount);
        for (ServerPlayer player : players) {
            if (idx.has(RegionTask.TYPE))
                Settling.settleEntries(player, idx.entries(RegionTask.TYPE, player.getUUID()), new HashSet<>());
            for (TaskType<?> place : StateTasks.PLACES) {
                if (idx.has(place))
                    Settling.settleEntries(player, idx.entries(place, player.getUUID()), new HashSet<>());
                QuestStarts.stateStarts(player, place, def -> def instanceof PlaceTask here && here.holds(player));
            }
            QuestStarts.stateStarts(player, AdvancementTask.TYPE, def -> def instanceof AdvancementTask advancement
                    && advancement.earnedBy(player));
            if (tickCount % StatTasks.PERIOD == 0)
                StatTasks.step(player);
            QuestStarts.stateStarts(player, LocationTask.TYPE, def -> def instanceof LocationTask loc
                    && loc.dimension().equals(player.level().dimension()) && loc.area().contains(player.blockPosition())
                    && loc.allows(player));
            QuestStarts.stateStarts(player, ItemTask.TYPE, def -> def instanceof ItemTask item
                    && Delivery.count(player, item.item()) >= item.count());
        }
        if (tickCount % SWEEP == 0 && (!idx.requirementStarts().isEmpty() || !idx.guideStarts().isEmpty()))
            for (ServerPlayer player : players) {
                QuestStarts.requirementStarts(player, idx.requirementStarts(), false);
                GuideQueue.release(player, false);
            }
        boolean locations = idx.hasLocations();
        boolean items = idx.has(ItemTask.TYPE);
        if (!items) {
            dirty.clear();
            dirtyAll = false;
        }
        Map<UUID, JournalPackets.GatherWait> waits = new HashMap<>();
        if (!locations && !items) {
            GatherWaits.send(players, waits);
            return;
        }
        boolean sweep = dirtyAll || tickCount % SWEEP == 0;
        for (ServerPlayer player : players) {
            if (locations)
                checkLocation(player, idx, waits);
            if (items) {
                int changes = player.getInventory().getTimesChanged();
                Integer last = lastChanges.put(player.getUUID(), changes);
                boolean inventoryDirty = dirty.remove(player.getUUID());
                if (sweep || inventoryDirty || last == null || last != changes)
                    Settling.settleEntries(player, idx.entries(ItemTask.TYPE, player.getUUID()), new HashSet<>());
            }
        }
        GatherWaits.send(players, waits);
        // Recounts can grant items or change external storage. Keep those new notifications for the next step.
        dirtyAll = false;
    }

    private static void checkLocation(ServerPlayer player, ActiveTasks idx, Map<UUID, JournalPackets.GatherWait> waits) {
        var pos = player.blockPosition();
        var dimension = player.level().dimension();
        if (!idx.mayHaveLocation(dimension, pos))
            return; // the common case: nothing to look at in this chunk
        UUID self = player.getUUID();
        idx.locationsAt(dimension, pos, entry -> {
            LocationTask location = (LocationTask) entry.def();
            if (!entry.owner().equals(self) || !location.allows(player))
                return;
            if (location.everyone() && !reachedTask(player.server, self, entry.quest(), entry.task()))
                return;     // already done, or an earlier task still to do: nobody to wait for yet
            List<String> missing = location.everyone() ? missingFrom(player.server, location, entry.quest(), entry.task()) : List.of();
            if (!missing.isEmpty())
                waits.put(self, new JournalPackets.GatherWait(entry.quest().id(), missing));
            else if (QuestStates.addProgress(player.server, entry.owner(), entry.quest(), entry.task(), 1))
                // its "fires" runs inside the progress, as for every task (Task#fires), and its toast at the end of the tick
                Settling.settle(player, entry.owner(), entry.quest(), false);
        });
    }

    /**
     * The players online not yet in the area, or who have not done the tasks before this one; empty when all are here. When
     * each player follows their own story, only those who have the quest under way are waited for, unless the quest waits
     * for everybody ({@link Together#waits}).
     */
    private static List<String> missingFrom(MinecraftServer server, LocationTask location, Quest quest, int task) {
        List<String> missing = new ArrayList<>();
        boolean onlyTakers = Together.separate(server) && !Together.waits(server, quest);
        for (ServerPlayer other : server.getPlayerList().getPlayers())
            if (!other.isSpectator() && (!onlyTakers || QuestStates.status(other, quest) == QuestStatus.ACTIVE)
                    && !reached(server, other, location, quest, task))
                missing.add(other.getGameProfile().getName());
        return missing;
    }

    /** This task is the player's to do now: not done yet, and every task before it is. */
    private static boolean reachedTask(MinecraftServer server, UUID player, Quest quest, int task) {
        if (QuestStates.isTaskDone(server, player, quest, task))
            return false;
        return earlierTasksDone(server, player, quest, task);
    }

    private static boolean reached(MinecraftServer server, ServerPlayer other, LocationTask location, Quest quest, int task) {
        if (!other.level().dimension().equals(location.dimension()) || !location.area().contains(other.blockPosition()))
            return false;
        QuestStatus status = QuestStates.status(server, other.getUUID(), quest);
        if (status == QuestStatus.COMPLETED)
            return true;
        return status == QuestStatus.ACTIVE && earlierTasksDone(server, other.getUUID(), quest, task);
    }

    private static boolean earlierTasksDone(MinecraftServer server, UUID player, Quest quest, int task) {
        for (int i = 0; i < task; i++)
            if (!QuestStates.isTaskDone(server, player, quest, i))
                return false;
        return true;
    }
}
