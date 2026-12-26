package dev.carb.frontierquests.find;

import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.registry.QuestEntities;
import dev.carb.frontierquests.runtime.ActiveTasks;
import dev.carb.frontierquests.runtime.QuestRuntime;
import dev.carb.frontierquests.api.task.DeliverTask;
import dev.carb.frontierquests.api.task.ItemTask;
import dev.carb.frontierquests.api.task.KillTask;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import dev.carb.frontierquests.api.quest.GiveResult;

/** Mob drops: ordinary quest items, and once-only quest invitations reserved for the killer's owner. */
public final class QuestFinds {
    private static UUID finding;
    private record Pending(LivingDropsEvent event, ServerPlayer killer) {}
    private static final List<Pending> pending = new ArrayList<>();
    private QuestFinds() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LivingDropsEvent.class, QuestFinds::drops);
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> flush(e.getServer()));
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> pending.clear());
    }

    public static boolean isFinding(ServerPlayer player) { return player.getUUID().equals(finding); }

    public static GiveResult acceptFound(ServerPlayer player, String quest) {
        UUID before = finding;
        finding = player.getUUID();
        try { return QuestStates.give(player, quest); }
        finally { finding = before; }
    }

    private static void drops(LivingDropsEvent event) {
        if (event.isCanceled() || !(event.getSource().getEntity() instanceof ServerPlayer player)
                || player instanceof FakePlayer)
            return;
        ActiveTasks index = QuestRuntime.index(player.server);
        for (ActiveTasks.Drop drop : index.drops(event.getEntity().getType())) {
            if (!drop.owner().equals(player.getUUID()))
                continue;
            ItemStack stack = drop.def().item().toStack(drop.def().count());
            if (stack.isEmpty() || !needsItem(player, drop, stack)
                    || player.getRandom().nextDouble() >= drop.def().chance())
                continue;
            event.getDrops().add(new ItemEntity(event.getEntity().level(), event.getEntity().getX(),
                    event.getEntity().getY(), event.getEntity().getZ(), stack));
        }
        if (!index.killStarts(event.getEntity().getType()).isEmpty())
            pending.add(new Pending(event, player));
    }

    /** World side effects wait until event dispatch finished, so even a late cancellation wins. */
    public static void flush(MinecraftServer server) {
        if (pending.isEmpty()) return;
        List<Pending> ready = pending.stream().filter(p -> p.killer().server == server).toList();
        pending.removeAll(ready);
        for (Pending p : ready)
            if (!p.event().isCanceled())
                foundDrops(p.event(), p.killer());
    }

    private static void foundDrops(LivingDropsEvent event, ServerPlayer player) {
        for (ActiveTasks.EventStart start : QuestRuntime.index(player.server).killStarts(event.getEntity().getType())) {
            Quest quest = start.quest();
            KillTask kill = (KillTask) start.def();
            if (QuestStates.hasReceived(player, quest) || !QuestStates.requirementsMet(player, quest)
                    || !kill.weapon().map(m -> m.matches(player.getMainHandItem())).orElse(true)
                    || player.getRandom().nextDouble() >= start.chance())
                continue;
            long now = player.server.overworld().getGameTime();
            UUID owner = player.getUUID();
            QuestDropEntity entity = QuestEntities.QUEST_DROP.get().create(event.getEntity().level());
            if (entity == null || !DropClaims.get(player.server).reserve(owner, quest.id(), entity.getUUID(), now))
                continue;
            entity.setup(quest, owner, now);
            entity.setPos(event.getEntity().position());
            entity.setDeltaMovement((player.getRandom().nextDouble() - .5) * .1, .2, (player.getRandom().nextDouble() - .5) * .1);
            if (!event.getEntity().level().addFreshEntity(entity))
                DropClaims.get(player.server).release(owner, quest.id(), entity.getUUID());
        }
    }

    /** Stop supplying an item once all the tasks that ask for it are done, even if another task keeps the quest active. */
    private static boolean needsItem(ServerPlayer player, ActiveTasks.Drop drop, ItemStack stack) {
        for (int i = 0; i < drop.quest().tasks().size(); i++) {
            var def = drop.quest().tasks().get(i).def();
            boolean matches = def instanceof ItemTask item && item.item().matches(stack)
                    || def instanceof DeliverTask deliver && deliver.matchingItems().matches(stack);
            if (matches && !QuestStates.isTaskDone(player.server, drop.owner(), drop.quest(), i))
                return true;
        }
        return false;
    }
}
