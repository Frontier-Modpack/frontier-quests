package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.task.CraftTask;
import dev.carb.frontierquests.api.task.KillTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.CraftingContainer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Kill and craft tasks: player actions counted through the active index, in the order the task mode allows. */
public final class ActionTasks {
    private ActionTasks() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LivingDeathEvent.class, ActionTasks::killed);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.ItemCraftedEvent.class, ActionTasks::crafted);
    }

    private static void killed(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getSource().getEntity() instanceof ServerPlayer player)
                || player instanceof FakePlayer)
            return;
        QuestRuntime.hit(player, KillTask.TYPE, def -> def instanceof KillTask task
                && task.entity().matches(event.getEntity().getType().builtInRegistryHolder())
                && task.weapon().map(m -> m.matches(player.getMainHandItem())).orElse(true), 1);
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer
                || !(event.getInventory() instanceof CraftingContainer) || event.getCrafting().isEmpty())
            return;
        QuestRuntime.hit(player, CraftTask.TYPE, def -> def instanceof CraftTask task
                && task.item().matches(event.getCrafting()), event.getCrafting().getCount());
    }
}
