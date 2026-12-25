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

final class StateTasks {
    static final List<TaskType<?>> PLACES = List.of(BiomeTask.TYPE, StructureTask.TYPE, DimensionTask.TYPE);

    private StateTasks() {}

    @Nullable
    static Long value(ServerPlayer player, UUID owner, Quest quest, int task) {
        TaskDef def = quest.tasks().get(task).def();
        if (def instanceof ItemTask item) {
            if (Delivery.isDeliverable(quest, task))
                return null;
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
        if (def instanceof RegionTask region)
            return Math.max(QuestStates.progress(player.server, owner, quest, task), WorldActionTasks.regionValue(player, region.id()));
        if (def instanceof PlaceTask place)
            return onceDone(player, owner, quest, task, () -> place.holds(player));
        if (def instanceof AdvancementTask advancement)
            return onceDone(player, owner, quest, task, () -> advancement.earnedBy(player));
        if (def instanceof StatTask stat && !stat.sinceStart())
            return stat.total(player);
        return null;
    }

    private static long onceDone(ServerPlayer player, UUID owner, Quest quest, int task, BooleanSupplier now) {
        return QuestStates.progress(player.server, owner, quest, task) > 0 || now.getAsBoolean() ? 1 : 0;
    }

    static boolean hasCarriedItems(Quest quest) {
        for (int i = 0; i < quest.tasks().size(); i++)
            if (isCarried(quest, i))
                return true;
        return false;
    }

    private static boolean isCarried(Quest quest, int task) {
        return quest.tasks().get(task).def() instanceof ItemTask && !Delivery.isDeliverable(quest, task);
    }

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
