package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.task.AdvancementTask;
import dev.carb.frontierquests.api.task.BiomeTask;
import dev.carb.frontierquests.api.task.CounterTask;
import dev.carb.frontierquests.api.task.DimensionTask;
import dev.carb.frontierquests.api.task.PlaceTask;
import dev.carb.frontierquests.api.task.StatTask;
import dev.carb.frontierquests.api.task.StructureTask;
import dev.carb.frontierquests.api.task.EntityAtTask;
import dev.carb.frontierquests.api.task.ItemTask;
import dev.carb.frontierquests.api.task.QuestsTask;
import dev.carb.frontierquests.api.task.RegionTask;
import dev.carb.frontierquests.api.task.RestoreTask;
import dev.carb.frontierquests.api.task.SiteTask;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * The tasks that describe a state of the world and not an event: carrying items, a counter, quests completed,
 * pieces mended, site cells built, an entity or the player in a place. Their progress is computed when the quest is
 * accepted and whenever something they depend on
 * changes, and it can go down again.
 */
final class StateTasks {
    /** The tasks about where the player stands ({@link PlaceTask}), watched by the periodic step. */
    static final List<TaskType<?>> PLACES = List.of(BiomeTask.TYPE, StructureTask.TYPE, DimensionTask.TYPE);

    private StateTasks() {}

    /** The current value of a state task, or null if the task is not a state task (or is handed to the giver). */
    @Nullable
    static Long value(ServerPlayer player, UUID owner, Quest quest, int task) {
        TaskDef def = quest.tasks().get(task).def();
        if (def instanceof ItemTask item) {
            if (Delivery.isDeliverable(quest, task))
                return null;
            if (isUsedUp(player, owner, quest, task, item))
                return item.target();
            return Delivery.count(player, item.item());
        }
        if (def instanceof CounterTask counter)
            return QuestProgress.get(player.server).counter(counter.scope(), player.getUUID(), counter.id());
        if (def instanceof RestoreTask restore)
            return restore.mended();
        if (def instanceof SiteTask site)
            return site.done();
        if (def instanceof QuestsTask quests)
            return completed(player, quests);
        if (def instanceof EntityAtTask)
            return EntityTasks.value(player, owner, quest, task);
        if (def instanceof RegionTask region)        // entering counts once: walking out again takes nothing back
            return Math.max(QuestStates.progress(player.server, owner, quest, task), WorldActionTasks.regionValue(player, region.id()));
        if (def instanceof PlaceTask place)          // the same for a biome, a structure, a dimension
            return onceDone(player, owner, quest, task, () -> place.holds(player));
        if (def instanceof AdvancementTask advancement)
            return onceDone(player, owner, quest, task, () -> advancement.earnedBy(player));
        if (def instanceof StatTask stat && !stat.sinceStart())   // else what is awarded is counted (StatTasks)
            return stat.total(player);
        return null;
    }

    /** 1 once the condition held, and from then on for the whole run of the quest; it is not looked at again. */
    private static long onceDone(ServerPlayer player, UUID owner, Quest quest, int task, BooleanSupplier now) {
        return QuestStates.progress(player.server, owner, quest, task) > 0 || now.getAsBoolean() ? 1 : 0;
    }

    /** Whether the quest has an {@code item} task that is carried (not handed to the giver). */
    static boolean hasCarriedItems(Quest quest) {
        for (int i = 0; i < quest.tasks().size(); i++)
            if (isCarried(quest, i))
                return true;
        return false;
    }

    /**
     * Whether the carried items have already served: a later task that is not itself about carrying has moved, in a
     * sequence or for a task marked {@code used_up}. Using or handing over the items must not ask for them again.
     */
    private static boolean isUsedUp(ServerPlayer player, UUID owner, Quest quest, int task, ItemTask item) {
        if (!item.usedUp() && quest.taskMode() != Quest.TaskMode.SEQUENCE)
            return false;
        for (int i = task + 1; i < quest.tasks().size(); i++)
            if (!isCarried(quest, i) && QuestStates.progress(player.server, owner, quest, i) > 0)
                return true;
        return false;
    }

    private static boolean isCarried(Quest quest, int task) {
        return quest.tasks().get(task).def() instanceof ItemTask && !Delivery.isDeliverable(quest, task);
    }

    /** How many of the listed quests the player completed (or only took, for an entry with {@code @active}). */
    private static long completed(ServerPlayer player, QuestsTask task) {
        long n = 0;
        for (String value : task.quests()) {
            var entry = QuestsTask.entry(value);
            Quest quest = entry == null ? null : Quests.book().quest(entry.questId());
            if (quest == null)
                continue;
            if (entry.taken() ? taken(player, quest) : QuestStates.hasCompleted(player, quest))
                n++;
        }
        return n;
    }

    private static boolean taken(ServerPlayer player, Quest quest) {
        var status = QuestStates.status(player, quest);
        return status == QuestStatus.ACTIVE || status == QuestStatus.COMPLETED;
    }
}
