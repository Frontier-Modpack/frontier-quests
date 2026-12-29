package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.match.Area;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.task.EntityAtTask;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/** The {@code entity_at} state tasks: an entity of a kind in an area, checked every 20 ticks for the owners online. */
public final class EntityTasks {
    private EntityTasks() {}

    /** Current task value (0 or 1), or {@code null} when this isn't an entity task. */
    @Nullable
    public static Long value(ServerPlayer player, UUID owner, Quest quest, int taskIndex) {
        if (!(quest.tasks().get(taskIndex).def() instanceof EntityAtTask task))
            return null;
        if (isPassed(player.server, owner, quest, taskIndex))
            return 1L;
        ServerLevel level = player.server.getLevel(task.dimension());
        if (level == null)
            return 0L;
        return matchingPlayer(level, task, candidates(player, owner, quest)) == null ? 0L : 1L;
    }

    /** Rechecks active entity tasks every 20 ticks. Only indexed tasks are visited and each query is limited to its area. */
    public static void tick(MinecraftServer server, Collection<ServerPlayer> players, int tickCount) {
        if (tickCount % 20 != 0)
            return;
        ActiveTasks index = QuestRuntime.index(server);
        if (!index.has(EntityAtTask.TYPE))
            return;
        for (ActiveTasks.Entry entry : index.all(EntityAtTask.TYPE)) {
            ServerPlayer fallback = online(entry.owner(), players);
            if (fallback == null || isPassed(server, entry.owner(), entry.quest(), entry.task()))
                continue;
            EntityAtTask task = (EntityAtTask) entry.def();
            ServerLevel level = server.getLevel(task.dimension());
            ServerPlayer matching = level == null ? null : matchingPlayer(level, task, candidates(fallback, entry.owner(), entry.quest()));
            long value = matching == null ? 0L : 1L;
            if (!QuestStates.setProgress(server, entry.owner(), entry.quest(), entry.task(), value))
                continue;
            Settling.settle(matching == null ? fallback : matching, entry.owner(), entry.quest(), false);
        }
    }

    /**
     * Whether a sequence has gone past this task: the entity was there when it had to be, and leaving afterwards must
     * not send the player back. The last task of a quest, and any task outside a sequence, still follows the entity.
     */
    private static boolean isPassed(MinecraftServer server, UUID owner, Quest quest, int task) {
        return quest.taskMode() == Quest.TaskMode.SEQUENCE && task < quest.tasks().size() - 1
                && QuestStates.progress(server, owner, quest, task) > 0;
    }

    /** Who the entity may count for: the owner only (quests are personal). */
    private static List<ServerPlayer> candidates(ServerPlayer player, UUID owner, Quest quest) {
        return player.getUUID().equals(owner) ? List.of(player) : List.of();
    }

    @Nullable
    private static ServerPlayer matchingPlayer(ServerLevel level, EntityAtTask task, List<ServerPlayer> players) {
        if (players.isEmpty())
            return null;
        Area area = task.area();
        AABB bounds = area.toAabb();
        for (Entity entity : level.getEntities((Entity) null, bounds,
                found -> area.contains(found.blockPosition()) && task.entity().matches(found.getType().builtInRegistryHolder()))) {
            for (ServerPlayer player : players) {
                boolean all = true;
                for (var condition : task.conditions()) {
                    if (!condition.test(entity, player)) {
                        all = false;
                        break;
                    }
                }
                if (all)
                    return player;
            }
        }
        return null;
    }

    /** The owner among the players of this step, or null when they are not one of them. */
    @Nullable
    private static ServerPlayer online(UUID owner, Collection<ServerPlayer> players) {
        for (ServerPlayer player : players)
            if (player.getUUID().equals(owner))
                return player;
        return null;
    }
}
