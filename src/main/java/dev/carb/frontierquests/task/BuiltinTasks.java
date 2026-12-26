package dev.carb.frontierquests.task;

import dev.carb.frontierquests.api.QuestRegistries;
import dev.carb.frontierquests.api.task.AdvancementTask;
import dev.carb.frontierquests.api.task.BiomeTask;
import dev.carb.frontierquests.api.task.BreakBlockTask;
import dev.carb.frontierquests.api.task.CheckmarkTask;
import dev.carb.frontierquests.api.task.CounterTask;
import dev.carb.frontierquests.api.task.CraftTask;
import dev.carb.frontierquests.api.task.DeliverTask;
import dev.carb.frontierquests.api.task.DimensionTask;
import dev.carb.frontierquests.api.task.EntityAtTask;
import dev.carb.frontierquests.api.task.ItemTask;
import dev.carb.frontierquests.api.task.JoinTask;
import dev.carb.frontierquests.api.task.KillTask;
import dev.carb.frontierquests.api.task.LocationTask;
import dev.carb.frontierquests.api.task.PlaceBlockTask;
import dev.carb.frontierquests.api.task.QuestsTask;
import dev.carb.frontierquests.api.task.RegionTask;
import dev.carb.frontierquests.api.task.RequirementsTask;
import dev.carb.frontierquests.api.task.RestoreTask;
import dev.carb.frontierquests.api.task.SiteTask;
import dev.carb.frontierquests.api.task.StatTask;
import dev.carb.frontierquests.api.task.StructureTask;
import dev.carb.frontierquests.api.task.TalkTask;
import dev.carb.frontierquests.api.task.TradeTask;
import dev.carb.frontierquests.api.task.TriggerTask;
import dev.carb.frontierquests.api.task.UseBlockTask;

/** The task types of Frontier Quests. */
public final class BuiltinTasks {
    private BuiltinTasks() {}

    public static void register() {
        var tasks = QuestRegistries.TASKS;
        tasks.register(JoinTask.TYPE);
        tasks.register(TalkTask.TYPE);
        tasks.register(LocationTask.TYPE);
        tasks.register(UseBlockTask.TYPE);
        tasks.register(EntityAtTask.TYPE);
        tasks.register(KillTask.TYPE);
        tasks.register(ItemTask.TYPE);
        tasks.register(DeliverTask.TYPE);
        tasks.register(TriggerTask.TYPE);
        tasks.register(CounterTask.TYPE);
        tasks.register(QuestsTask.TYPE);
        tasks.register(BreakBlockTask.TYPE);
        tasks.register(PlaceBlockTask.TYPE);
        tasks.register(CraftTask.TYPE);
        tasks.register(RegionTask.TYPE);
        tasks.register(BiomeTask.TYPE);
        tasks.register(StructureTask.TYPE);
        tasks.register(DimensionTask.TYPE);
        tasks.register(AdvancementTask.TYPE);
        tasks.register(StatTask.TYPE);
        tasks.register(TradeTask.BUY);
        tasks.register(TradeTask.SELL);
        tasks.register(CheckmarkTask.TYPE);
        tasks.register(RestoreTask.TYPE);
        tasks.register(SiteTask.TYPE);
        tasks.register(RequirementsTask.TYPE);
    }
}
