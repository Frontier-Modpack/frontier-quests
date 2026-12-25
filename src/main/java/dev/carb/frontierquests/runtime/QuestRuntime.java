package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.task.AdvancementTask;
import dev.carb.frontierquests.api.QuestItemSources;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.event.QuestAcceptedEvent;
import dev.carb.frontierquests.api.event.QuestCompletedEvent;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.progress.StateListener;
import dev.carb.frontierquests.api.quest.Quest;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.StatAwardEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

@org.jetbrains.annotations.ApiStatus.Internal
public final class QuestRuntime {
    private QuestRuntime() {}

    public static void register() {
        ActionTasks.register();
        BlockActionTasks.register();
        QuestStates.setListener(new StateListener() {
            @Override
            public void activated(MinecraftServer server, UUID owner, Quest quest) {
                RuntimeIndex.get(server).add(owner, quest);
            }

            @Override
            public void deactivated(MinecraftServer server, UUID owner, Quest quest) {
                RuntimeIndex.get(server).remove(owner, quest);
            }
        });
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ServerTickEvent.Post.class, e -> {
            int tick = e.getServer().getTickCount();
            if (tick % PeriodicStep.PERIOD == 0) {
                Logins.welcomeArrivals(e.getServer(), tick);
                tick(e.getServer(), e.getServer().getPlayerList().getPlayers(), tick);
            }
        });
        bus.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
                Colony.onLogin(player);
                Logins.loggedIn(player);
                settleTogether(player.server);
            }
        });
        bus.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> {
            UUID id = e.getEntity().getUUID();
            if (e.getEntity() instanceof ServerPlayer player)
                StatTasks.credit(player);
            Logins.forget(id);
            PeriodicStep.forget(id);
            GatherWaits.forget(id);
            QuestStarts.forget(id);
            if (e.getEntity() instanceof ServerPlayer player)
                Colony.onLogout(player);
        });
        bus.addListener(ServerStoppedEvent.class, e -> {
            reset();
            GatherWaits.clear();
            QuestItemSources.forgetHandOver();
            dev.carb.frontierquests.api.Givers.clearStandIns();
        });
        bus.addListener(QuestAcceptedEvent.class, e -> QuestReactions.accepted(e.getPlayer(), e.getQuest(), e.getOwner()));
        bus.addListener(QuestCompletedEvent.class, e -> QuestReactions.completed(e.getCompleter(), e.getQuest(), e.getOwner()));
        bus.addListener(dev.carb.frontierquests.api.event.QuestTaskCompletedEvent.class, e -> {
            if (e.getPlayer() != null) QuestReactions.taskCompleted(e.getPlayer(), e.getQuest());
        });
        bus.addListener(AdvancementEvent.AdvancementProgressEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer player && e.getAdvancementProgress().isDone())
                advancementEarned(player, e.getAdvancement().id());
        });
        bus.addListener(EventPriority.LOWEST, StatAwardEvent.class, StatTasks::onAward);
        MeantForItems.register(bus);
        bus.addListener(ItemEntityPickupEvent.Post.class, e -> markDirty(e.getPlayer()));
        bus.addListener(ItemTossEvent.class, e -> markDirty(e.getPlayer()));
        bus.addListener(PlayerEvent.ItemCraftedEvent.class, e -> markDirty(e.getEntity()));
        bus.addListener(PlayerEvent.ItemSmeltedEvent.class, e -> markDirty(e.getEntity()));
        bus.addListener(PlayerContainerEvent.Open.class, e -> markDirty(e.getEntity()));
        bus.addListener(PlayerContainerEvent.Close.class, e -> markDirty(e.getEntity()));
    }

    public static void reset() {
        RuntimeIndex.clear();
        Logins.clear();
        PeriodicStep.clear();
        QuestStarts.clear();
        StatTasks.clear();
    }

    private static void advancementEarned(ServerPlayer player, ResourceLocation id) {
        ActiveTasks idx = RuntimeIndex.get(player.server);
        if (!idx.has(AdvancementTask.TYPE))
            return;
        Settling.settleEntries(player, idx.entries(AdvancementTask.TYPE, player.getUUID()).stream()
                .filter(entry -> entry.def() instanceof AdvancementTask task && task.advancement().equals(id)).toList(), new HashSet<>());
    }

    public static ActiveTasks index(MinecraftServer server) {
        return RuntimeIndex.get(server);
    }

    public static void markDirty(Player player) {
        PeriodicStep.markDirty(player);
    }

    public static boolean hit(ServerPlayer player, TaskType<?> type, Predicate<TaskDef> filter, long amount) {
        return EventTasks.hit(player, type, filter, amount);
    }

    public static java.util.List<String> askable(ServerPlayer player, String giver) {
        return EventTasks.askable(player, giver);
    }

    public static void asked(ServerPlayer player, String giver, String questId) {
        EventTasks.asked(player, giver, questId);
    }

    public static java.util.List<ActiveTasks.Entry> openTasks(ServerPlayer player, TaskType<?> type) {
        return EventTasks.open(player, type);
    }

    public static boolean finishTask(ServerPlayer player, TaskType<?> type, String questId, int task) {
        return EventTasks.finish(player, type, questId, task);
    }

    public static void talked(ServerPlayer player, String giver) {
        EventTasks.talked(player, giver);
    }

    public static java.util.Optional<dev.carb.frontierquests.api.quest.Quest> giveLostGift(ServerPlayer player, String giver) {
        return LostGifts.giveAgain(player, giver);
    }

    public static java.util.List<dev.carb.frontierquests.api.task.DeliverTask> awaited(ServerPlayer player) {
        return LostGifts.awaited(player);
    }

    public static void trigger(ServerPlayer player, ResourceLocation id) {
        EventTasks.trigger(player, id);
    }

    public static void startFromEvent(ServerPlayer player, TaskType<?> type, Predicate<TaskDef> filter) {
        QuestStarts.fromEvent(player, type, filter);
    }

    public static void setCounter(MinecraftServer server, ResourceLocation id, long value) {
        WorldProgress.setCounter(server, id, value);
    }

    public static void setPlayerCounter(MinecraftServer server, UUID player, ResourceLocation id, long value,
                                        @Nullable ServerPlayer actor) {
        WorldProgress.setPlayerCounter(server, player, id, value, actor);
    }

    public static void restoreChanged(MinecraftServer server, String group, boolean resized) {
        WorldProgress.restoreChanged(server, group, resized);
    }

    public static Set<String> restoreGroups(ServerPlayer player) {
        return WorldProgress.restoreGroups(player);
    }

    public static void siteChanged(MinecraftServer server, ResourceLocation site, boolean resized) {
        WorldProgress.siteChanged(server, site, resized);
    }

    public static Set<ResourceLocation> siteGroups(ServerPlayer player) {
        return WorldProgress.siteGroups(player);
    }

    public static void settleTogether(MinecraftServer server) {
        Settling.settleTogether(server);
    }

    public static void tick(MinecraftServer server, Collection<ServerPlayer> players, int tickCount) {
        PeriodicStep.tick(server, players, tickCount);
    }

    public static void setGatherWait(UUID player, @Nullable String quest, List<String> names) {
        GatherWaits.set(player, quest, names);
    }

    public static void welcomeNow(ServerPlayer player) {
        Logins.welcomeNow(player);
    }

    public static void onLogin(ServerPlayer player) {
        Logins.onLogin(player);
    }

    public static void grantHeld(ServerPlayer player) {
        RewardGrants.grantHeld(player);
    }
}
