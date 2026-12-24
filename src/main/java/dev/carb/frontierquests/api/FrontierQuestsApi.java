package dev.carb.frontierquests.api;

import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.reward.Rewards;
import dev.carb.frontierquests.runtime.Delivery;
import dev.carb.frontierquests.runtime.QuestRuntime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import dev.carb.frontierquests.api.quest.AbandonResult;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.DeliverResult;
import dev.carb.frontierquests.api.quest.QuestPreview;

public final class FrontierQuestsApi {
    private static final FrontierQuestsApi INSTANCE = new FrontierQuestsApi();

    private FrontierQuestsApi() {}

    public static FrontierQuestsApi get() {
        return INSTANCE;
    }

    public void trigger(ServerPlayer player, ResourceLocation id) {
        QuestRuntime.trigger(player, id);
    }

    public void restoreChanged(MinecraftServer server, String group, boolean resized) {
        QuestRuntime.restoreChanged(server, group, resized);
    }

    public java.util.Set<String> restoreGroups(ServerPlayer player) {
        return QuestRuntime.restoreGroups(player);
    }

    public void siteChanged(MinecraftServer server, ResourceLocation site, boolean resized) {
        QuestRuntime.siteChanged(server, site, resized);
    }

    public java.util.Set<ResourceLocation> siteGroups(ServerPlayer player) {
        return QuestRuntime.siteGroups(player);
    }

    public void trigger(ServerPlayer player, String id) {
        trigger(player, ResourceLocation.parse(id));
    }

    public java.util.List<String> askable(ServerPlayer player, String giverId) {
        return QuestRuntime.askable(player, giverId);
    }

    public void asked(ServerPlayer player, String giverId, String questId) {
        QuestRuntime.asked(player, giverId, questId);
    }

    public record OpenTask(Quest quest, int task, TaskDef def) {}

    public List<OpenTask> openTasks(ServerPlayer player, TaskType<?> type) {
        return QuestRuntime.openTasks(player, type).stream().map(e -> new OpenTask(e.quest(), e.task(), e.def())).toList();
    }

    public boolean finishTask(ServerPlayer player, TaskType<?> type, String questId, int task) {
        return QuestRuntime.finishTask(player, type, questId, task);
    }

    public boolean advance(ServerPlayer player, TaskType<?> type, java.util.function.Predicate<TaskDef> filter, long amount) {
        return QuestRuntime.hit(player, type, filter, amount);
    }

    public void answered(ServerPlayer player, String questId, int task, net.minecraft.network.chat.Component who,
                         net.minecraft.network.chat.Component line) {
        dev.carb.frontierquests.api.quest.Quest quest = QuestLookup.quest(questId);
        if (quest != null)
            dev.carb.frontierquests.progress.QuestStates.setAnswer(player.server, player.getUUID(), quest, task, who, line);
    }

    public void siteNeeds(MinecraftServer server, ResourceLocation site, @org.jetbrains.annotations.Nullable String stageId,
                          int stageIndex, java.util.Map<ResourceLocation, Integer> items) {
        dev.carb.frontierquests.runtime.SiteNeeds.set(server, site, stageId, stageIndex, items);
    }

    public void talked(ServerPlayer player, String giverId) {
        QuestRuntime.talked(player, giverId);
    }

    public Optional<Quest> giveLostGift(ServerPlayer player, String giverId) {
        return QuestRuntime.giveLostGift(player, giverId);
    }

    public List<dev.carb.frontierquests.api.task.DeliverTask> awaited(ServerPlayer player) {
        return QuestRuntime.awaited(player);
    }

    public void setCounter(ResourceLocation id, long value) {
        QuestRuntime.setCounter(server(), id, value);
    }

    public void setCounter(String id, long value) {
        setCounter(ResourceLocation.parse(id), value);
    }

    public long counter(ResourceLocation id) {
        return QuestProgress.get(server()).counter(id);
    }

    public long counter(String id) {
        return counter(ResourceLocation.parse(id));
    }

    public void addPlayerCounter(ServerPlayer player, ResourceLocation id, long delta) {
        long value = Math.max(0, QuestProgress.get(player.server).playerCounter(player.getUUID(), id) + delta);
        QuestRuntime.setPlayerCounter(player.server, player.getUUID(), id, value, player);
    }

    public void setPlayerCounter(MinecraftServer server, UUID player, ResourceLocation id, long value) {
        QuestRuntime.setPlayerCounter(server, player, id, Math.max(0, value), null);
    }

    public long playerCounter(ServerPlayer player, ResourceLocation id) {
        return playerCounter(player.getUUID(), id);
    }

    public long playerCounter(UUID player, ResourceLocation id) {
        return QuestProgress.get(server()).playerCounter(player, id);
    }

    public boolean doneBeforeStory(UUID player, String questId) {
        var data = QuestProgress.get(server()).owner(player);
        return data != null && data.wasDoneBeforeStory(questId);
    }

    public boolean isCompleted(ServerPlayer player, String questId) {
        Quest quest = Quests.book().quest(questId);
        return quest != null && QuestStates.hasCompleted(player, quest);
    }

    public boolean isCompleted(MinecraftServer server, UUID player, String questId) {
        Quest quest = Quests.book().quest(questId);
        return quest != null && QuestStates.hasCompleted(server, player, quest);
    }

    public boolean completedByAnyone(MinecraftServer server, String questId) {
        return QuestProgress.get(server).completedQuestIds().contains(questId);
    }

    public java.util.Set<UUID> completedBy(MinecraftServer server, String questId) {
        java.util.Set<UUID> players = new java.util.HashSet<>();
        QuestProgress.get(server).forEachCompleted((player, quest, at) -> {
            if (quest.equals(questId))
                players.add(player);
        });
        return players;
    }

    public boolean complete(ServerPlayer player, String questId) {
        return QuestStates.complete(player, questId) == CompleteResult.OK;
    }

    public long idleDays(ServerPlayer player, String questId) {
        Quest quest = Quests.book().quest(questId);
        return quest == null ? -1 : QuestStates.idleDays(player.server, player.getUUID(), quest);
    }

    public java.util.Map<Quest, Long> idleMainQuests(ServerPlayer player) {
        var data = QuestProgress.get(player.server).owner(player.getUUID());
        if (data == null)
            return java.util.Map.of();
        java.util.Map<Quest, Long> idle = new java.util.HashMap<>();
        for (var entry : java.util.List.copyOf(data.quests().entrySet())) {
            Quest quest = entry.getValue().isActive() ? Quests.book().quest(entry.getKey()) : null;
            if (quest != null && !quest.isRepeatable() && !quest.event() && QuestStates.isMission(player, quest))
                idle.put(quest, QuestStates.idleDays(player.server, player.getUUID(), quest));
        }
        return idle;
    }

    public int chapter(MinecraftServer server, UUID player) {
        return dev.carb.frontierquests.progress.StoryProgress.reached(QuestProgress.get(server), player);
    }

    public int chapterOfTheTown(MinecraftServer server) {
        return dev.carb.frontierquests.progress.StoryProgress.reachedByAnyone(QuestProgress.get(server));
    }

    public int chapterCount() {
        return Quests.book().story().chapterCount();
    }

    public int chapterIndex(String chapterId) {
        return Quests.book().story().indexOf(chapterId);
    }

    public int chapterOf(String questId) {
        return Quests.book().chapterOf(questId);
    }

    public boolean isMission(ServerPlayer player, Quest quest) {
        return QuestStates.isMission(player, quest);
    }

    public int sideQuests(ServerPlayer player) {
        return QuestStates.sideQuests(player);
    }

    public boolean sideFull(ServerPlayer player) {
        return QuestStates.sideFull(player);
    }

    public boolean giverFull(ServerPlayer player, String giverId) {
        return QuestStates.giverFull(player, giverId);
    }

    public QuestStatus status(ServerPlayer player, String questId) {
        return QuestStates.status(player, questId);
    }

    public List<Quest> offered(ServerPlayer player, String giverId) {
        return QuestStates.offered(player, giverId);
    }

    public List<Quest> waiting(ServerPlayer player, String giverId) {
        return QuestStates.waiting(player, giverId);
    }

    public long offeredSince(ServerPlayer player, Quest quest) {
        return QuestStates.offeredSince(player, quest);
    }

    public boolean offeredNow(ServerPlayer player, Quest quest) {
        return QuestStates.offeredNow(player, quest);
    }

    public boolean reachableNow(ServerPlayer player, Quest quest) {
        return QuestStates.reachableNow(player, quest);
    }

    public void setOfferSlots(OfferSlots.Rule rule) {
        OfferSlots.set(rule);
    }

    public void setOneOfferPerLine(boolean on) {
        OfferLines.setOnePerLine(on);
    }

    public void setOneOfferPerGiver(boolean on) {
        OfferLines.setOnePerGiver(on);
    }

    public void setSideLimit(int max) {
        dev.carb.frontierquests.progress.SideLimit.set(max);
    }

    public void setSidePerGiver(int max) {
        dev.carb.frontierquests.progress.SideLimit.setPerGiver(max);
    }

    public List<Quest> active(ServerPlayer player, String giverId) {
        return QuestStates.active(player, giverId);
    }

    public boolean isAlbumPage(Quest quest) {
        return dev.carb.frontierquests.quest.Quests.book().isAlbumPage(quest);
    }

    public List<Quest> albumToShow(ServerPlayer player, String giverId) {
        return dev.carb.frontierquests.runtime.Albums.toShow(player, giverId);
    }

    public List<Quest> showAlbum(ServerPlayer player, String giverId) {
        return dev.carb.frontierquests.runtime.Albums.show(player, giverId);
    }

    public void gatherWait(ServerPlayer player, @org.jetbrains.annotations.Nullable String questId, List<String> names) {
        dev.carb.frontierquests.runtime.QuestRuntime.setGatherWait(player.getUUID(), questId, names);
    }

    public AcceptResult accept(ServerPlayer player, String questId) {
        return QuestStates.accept(player, questId);
    }

    public List<Quest> offeredAt(ServerPlayer player, ResourceLocation block) {
        return QuestStates.offeredAt(player, block);
    }

    public List<Quest> acceptAt(ServerPlayer player, ResourceLocation block) {
        List<Quest> accepted = new java.util.ArrayList<>();
        for (Quest quest : QuestStates.offeredAt(player, block))
            if (QuestStates.accept(player, quest.id()) == AcceptResult.OK)
                accepted.add(quest);
        return accepted;
    }

    public AcceptResult acceptAt(ServerPlayer player, ResourceLocation block, String questId) {
        Quest quest = Quests.book().quest(questId);
        if (quest == null)
            return AcceptResult.UNKNOWN_QUEST;
        if (!quest.acceptAt().map(block::equals).orElse(false))
            return AcceptResult.NOT_OFFERED;
        return QuestStates.accept(player, questId);
    }

    public void limitTakenAt(ResourceLocation block, int max) {
        dev.carb.frontierquests.progress.TakenAtLimit.set(block, max);
    }

    public List<Quest> activeAt(ServerPlayer player, ResourceLocation block) {
        return dev.carb.frontierquests.progress.TakenAtLimit.active(player, block);
    }

    public boolean give(ServerPlayer player, String questId) {
        var quest = dev.carb.frontierquests.quest.Quests.book().quest(questId);
        return quest != null && quest.fixed()
                && QuestStates.give(player, questId, true) == dev.carb.frontierquests.api.quest.GiveResult.OK;
    }

    public boolean roomAt(ServerPlayer player, ResourceLocation block) {
        return dev.carb.frontierquests.progress.TakenAtLimit.hasRoom(player, block);
    }

    public AbandonResult abandon(ServerPlayer player, String questId) {
        return QuestStates.abandon(player, questId);
    }

    public DeliverResult deliver(ServerPlayer player, String giverId) {
        return Delivery.deliver(player, giverId);
    }

    public List<QuestPreview> deliverPreview(ServerPlayer player, String giverId) {
        return Delivery.preview(player, giverId);
    }

    public DeliverResult deliver(ServerPlayer player, String giverId, String questId) {
        return Delivery.deliver(player, giverId, questId);
    }

    public Optional<QuestPreview> deliverPreview(ServerPlayer player, String giverId, String questId) {
        return Delivery.preview(player, giverId, questId);
    }

    public boolean everybodyOnBoard(MinecraftServer server, ResourceLocation trigger) {
        return dev.carb.frontierquests.runtime.Together.missing(server, trigger).isEmpty();
    }

    public boolean onBoard(ServerPlayer player, ResourceLocation trigger) {
        return dev.carb.frontierquests.runtime.Together.aboard(player.server, player.getUUID(), trigger);
    }

    public java.util.List<dev.carb.frontierquests.api.quest.ColonyMember> colonyMembers(MinecraftServer server) {
        return dev.carb.frontierquests.runtime.Colony.members(server);
    }

    public boolean removeColonyMember(MinecraftServer server, String nameOrId) {
        var member = dev.carb.frontierquests.runtime.Colony.find(server, nameOrId);
        if (member == null || !dev.carb.frontierquests.runtime.Colony.remove(server, member.id()))
            return false;
        dev.carb.frontierquests.runtime.QuestRuntime.settleTogether(server);
        return true;
    }

    public void traded(ServerPlayer player, String shop, net.minecraft.world.item.ItemStack item, int count, boolean selling) {
        dev.carb.frontierquests.runtime.WorldActionTasks.traded(player, shop, item, count, selling);
    }

    public void setRegionProvider(@org.jetbrains.annotations.Nullable java.util.function.BiPredicate<ServerPlayer, String> regions) {
        dev.carb.frontierquests.runtime.WorldActionTasks.setRegionProvider(regions == null ? null : regions::test);
    }

    public void setDefaultNamespace(String namespace) {
        DefaultNamespace.set(namespace);
    }

    public void setRestoreSource(dev.carb.frontierquests.api.task.RestoreTask.Source source) {
        dev.carb.frontierquests.api.task.RestoreTask.source(source);
    }

    public void setSiteSource(dev.carb.frontierquests.api.task.SiteTask.Source source) {
        dev.carb.frontierquests.api.task.SiteTask.source(source);
    }

    public void madeByHand(ServerPlayer player, ItemStack stack) {
        if (!stack.isEmpty() && dev.carb.frontierquests.progress.MadeByHand.wanted(stack.getItemHolder()))
            QuestStates.addMade(player, BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount());
    }

    public void madeByHand(MinecraftServer server, UUID player, ItemStack stack) {
        if (!stack.isEmpty() && dev.carb.frontierquests.progress.MadeByHand.wanted(stack.getItemHolder()))
            QuestStates.addMade(server, player, BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount());
    }

    public long madeByHand(ServerPlayer player, Item item) {
        return QuestStates.made(player, BuiltInRegistries.ITEM.getKey(item));
    }

    public boolean isUnlocked(ServerPlayer player, ResourceLocation item) {
        return QuestStates.isUnlocked(player, item);
    }

    public boolean isUnlocked(ServerPlayer player, Item item) {
        return isUnlocked(player, BuiltInRegistries.ITEM.getKey(item));
    }

    public void onItemReward(java.util.function.BiPredicate<ServerPlayer, net.minecraft.world.item.ItemStack> teller) {
        dev.carb.frontierquests.reward.Rewards.onItemReward(teller);
    }

    public void deadline(String questId, java.util.function.ToLongFunction<ServerPlayer> lastDay) {
        Deadlines.register(questId, lastDay);
    }

    public void onRewardTrigger(ResourceLocation id, BiConsumer<ServerPlayer, Quest> handler) {
        Rewards.onTrigger(id, handler);
    }

    public void registerGiver(GiverInfo giver) {
        Givers.register(giver);
    }

    public void expectGivers(java.util.Collection<String> ids) {
        Givers.expect(ids);
    }

    public void giverAwayWhen(String giver, java.util.function.Predicate<net.minecraft.server.MinecraftServer> away) {
        Givers.awayWhen(giver, away);
    }

    public void standIn(String absent, @org.jetbrains.annotations.Nullable String present) {
        standIn(absent, present, quest -> false);
    }

    public void standIn(String absent, @org.jetbrains.annotations.Nullable String present,
                        java.util.function.Predicate<Quest> handedOver) {
        Givers.standIn(absent, present, handedOver);
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) dev.carb.frontierquests.net.JournalSync.markAll(server);
    }

    public void worldChanged(MinecraftServer server) {
        dev.carb.frontierquests.net.JournalSync.markAll(server);
    }

    public Optional<String> offeredBy(Quest quest) {
        return Givers.offeredBy(quest);
    }

    public Optional<GiverInfo> giver(String id) {
        return Givers.get(id);
    }

    public Collection<GiverInfo> givers() {
        return Givers.all();
    }

    public TypeRegistry<TaskType<?>> tasks() {
        return QuestRegistries.TASKS;
    }

    public TypeRegistry<RewardType<?>> rewards() {
        return QuestRegistries.REWARDS;
    }

    public TypeRegistry<ConditionType<?>> conditions() {
        return QuestRegistries.CONDITIONS;
    }

    public java.util.List<PooledDelivery.Need> pooledRemaining(ServerPlayer player, Collection<String> questIds) {
        return PooledDelivery.remaining(player, questIds);
    }

    public int pooledDeliver(ServerPlayer player, String questId, int task, net.minecraft.world.item.ItemStack stack, int max) {
        return PooledDelivery.deliver(player, questId, task, stack, max);
    }

    private static MinecraftServer server() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null)
            throw new IllegalStateException("No server is running");
        return server;
    }
}
