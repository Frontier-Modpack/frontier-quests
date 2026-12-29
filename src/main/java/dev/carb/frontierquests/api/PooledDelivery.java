package dev.carb.frontierquests.api;

import dev.carb.frontierquests.api.match.ItemMatcher;
import dev.carb.frontierquests.progress.*;
import dev.carb.frontierquests.quest.*;
import dev.carb.frontierquests.api.reward.ItemReward;
import dev.carb.frontierquests.reward.Rewards;
import dev.carb.frontierquests.runtime.*;
import dev.carb.frontierquests.net.JournalSync;
import dev.carb.frontierquests.api.task.DeliverTask;
import dev.carb.frontierquests.api.task.ItemTask;
import dev.carb.frontierquests.FrontierQuests;
import java.math.BigInteger;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Task;
import dev.carb.frontierquests.api.quest.ColonyMember;

/** Server-thread entry points shared by giver deliveries and the town's delivery crates. */
public final class PooledDelivery {
    /** {@code madeBySelf}: only the player's made-by-hand credit is taken ({@link FrontierQuestsApi#madeByHand(ServerPlayer, Item)}). */
    public record Need(String questId, int task, ItemMatcher item, long remaining, long target, long progress, boolean madeBySelf) {}
    private PooledDelivery() {}

    public static boolean has(Quest quest) { return quest.tasks().stream().anyMatch(Task::pooled); }
    public static boolean is(Quest quest, int task) {
        if (task < 0 || task >= quest.tasks().size()) return false;
        var def = quest.tasks().get(task).def();
        return quest.together() && quest.tasks().get(task).pooled()
                && (def instanceof DeliverTask || def instanceof ItemTask && quest.deliver().isPresent())
                && Delivery.consumes(quest, task);
    }

    public static long scaled(long count, double perColonist, int colonists) {
        double value = Math.ceil(count * (1 + perColonist * (Math.max(1, colonists) - 1)));
        return value >= Long.MAX_VALUE ? Long.MAX_VALUE : Math.max(count, (long) value);
    }

    /**
     * The run of the pool that a player who takes the quest now works on, called just before {@link #activate} when a
     * state becomes ACTIVE. A quest that repeats pools
     * each run on its own: once its run was closed (the first completion shares out the pool), the next player who
     * takes it again opens a fresh pool, so the goods of one run never fill the next. Who is still finishing the closed
     * run keeps the totals mirrored into his state ({@link #detached}). A quest that does not repeat has a single run.
     */
    public static int openEdition(MinecraftServer server, Quest quest) {
        if (!has(quest)) return 0;
        QuestProgress data = QuestProgress.get(server);
        PoolState pool = data.pools().get(quest.id());
        if (pool == null) return 0;
        if (pool.distributed && quest.isRepeatable()) {
            pool.nextEdition();
            data.setDirty();
        }
        return pool.edition;
    }

    /**
     * Whether the owner is finishing a run of a repeatable quest whose pool has moved on to the next run: his shared
     * tasks read the totals mirrored into his state, take no more goods and share out nothing when he closes.
     */
    public static boolean detached(MinecraftServer server, Quest quest, UUID owner) {
        QuestProgress data = QuestProgress.get(server);
        PoolState pool = data.pools().get(quest.id());
        QuestState state = data.state(owner, quest.id());
        return pool != null && state != null && state.poolEdition() != pool.edition;
    }

    /**
     * Called at the first ACTIVE transition, never from previewing an offered quest, and for every active quest when
     * a world loads. Each pooled task gets its target once, scaled by the colonists active at that moment (for one
     * player when each follows their own story: whoever joins only helps); a target
     * already in the pool is never computed again, so saved pools and their totals stay as they are.
     */
    public static void activate(MinecraftServer server, Quest quest) {
        if (!has(quest)) return;
        QuestProgress data = QuestProgress.get(server);
        PoolState pool = data.pools().get(quest.id());
        boolean created = pool == null;
        if (created) pool = new PoolState();
        int colonists = Together.separate(server) ? 1 : Math.max(1, Colony.activeMembers(server).size());
        boolean added = false;
        for (int i = 0; i < quest.tasks().size(); i++) {
            Task task = quest.tasks().get(i);
            if (!task.pooled() || pool.targets.containsKey(i)) continue;
            pool.targets.put(i, scaled(task.def().target(), task.perColonist(), colonists));
            pool.totals.put(i, 0L);
            importPersonal(server, data, quest, pool, i);
            added = true;
        }
        if (created) data.pools().put(quest.id(), pool);
        if (added) data.setDirty();
        QuestStates.syncPool(server, quest, pool);
    }

    /**
     * A task that was personal until now (an old save, or a quest that became pooled) already took goods from each
     * player: their progress is added to the new pool once, in UUID order, up to its target, and each one is counted
     * as a contributor for what he really handed over. Done before {@link QuestStates#syncPool} mirrors the total into
     * the personal states. A player who already completed the quest fills the pool and closes its rewards, unless the
     * quest repeats: there his completion may belong to an earlier run, and the run under way starts from its own goods.
     * Only the states of the pool's run count.
     */
    private static void importPersonal(MinecraftServer server, QuestProgress data, Quest quest, PoolState pool, int task) {
        long target = pool.targets.get(task);
        long base = quest.tasks().get(task).def().target();
        for (UUID owner : new TreeSet<>(data.ownerIds())) {
            QuestState previous = data.state(owner, quest.id());
            if (previous == null || previous.poolEdition() != pool.edition) continue;
            long total = pool.totals.getOrDefault(task, 0L);
            if (previous.isCompleted()) {
                if (quest.isRepeatable()) continue;
                pool.totals.put(task, target);
                pool.distributed = true;
                continue;
            }
            if (!previous.isActive()) continue;
            long delivered = Math.min(previous.progress(task), base);
            if (delivered <= 0) continue;
            pool.totals.put(task, Math.min(target, total + delivered));
            pool.taskContributions.computeIfAbsent(task, k -> new TreeMap<>()).merge(owner, delivered, Math::addExact);
            pool.contributions.merge(owner, delivered, Math::addExact);
            pool.names.put(owner, Colony.members(server).stream().filter(member -> member.id().equals(owner))
                    .map(ColonyMember::name).findFirst().orElse(owner.toString()));
        }
    }

    /** Rebuild after loading a world or changing the quest book. */
    public static void restore(MinecraftServer server) {
        Set<String> active = new LinkedHashSet<>();
        QuestProgress.get(server).forEachActive((owner, id, state) -> active.add(id));
        for (String id : active) {
            Quest quest = Quests.book().quest(id);
            if (quest != null && has(quest)) activate(server, quest);
        }
    }

    /** The target of the pool's current run (the base count while the quest has no pool yet). */
    public static long target(MinecraftServer server, Quest quest, int task) {
        if (!is(quest, task)) return quest.tasks().get(task).def().target();
        PoolState pool = QuestProgress.get(server).pools().get(quest.id());
        return pool == null ? quest.tasks().get(task).def().target()
                : pool.targets.getOrDefault(task, quest.tasks().get(task).def().target());
    }

    /** The target this owner works to: the current run's, or the one mirrored into his state if his run was closed. */
    public static long target(MinecraftServer server, UUID owner, Quest quest, int task) {
        if (is(quest, task) && detached(server, quest, owner))
            return QuestProgress.get(server).state(owner, quest.id()).target(task, quest.tasks().get(task).def().target());
        return target(server, quest, task);
    }

    public static ItemMatcher matcher(Quest quest, int task) {
        var def = quest.tasks().get(task).def();
        return def instanceof DeliverTask d ? d.matchingItems() : ((ItemTask) def).item();
    }

    public static List<Need> remaining(ServerPlayer player, Collection<String> questIds) {
        List<Need> out = new ArrayList<>();
        for (String id : new LinkedHashSet<>(questIds)) {
            Quest quest = Quests.book().quest(id);
            if (quest == null || QuestStates.status(player, quest) != QuestStatus.ACTIVE) continue;
            for (int i = 0; i < quest.tasks().size(); i++) {
                if (!is(quest, i) || !eligible(player, quest, i)) continue;
                long target = target(player.server, player.getUUID(), quest, i);
                long progress = QuestStates.progress(player.server, player.getUUID(), quest, i);
                if (progress < target) out.add(new Need(id, i, matcher(quest, i), target - progress, target, progress, madeBySelf(quest, i)));
            }
        }
        return List.copyOf(out);
    }

    private static boolean eligible(ServerPlayer player, Quest quest, int task) {
        return QuestStates.status(player, quest) == QuestStatus.ACTIVE
                && !detached(player.server, quest, player.getUUID())
                && QuestStates.taskOpen(player.server, player.getUUID(), quest, task)
                && (quest.taskMode() != Quest.TaskMode.ANY || !QuestStates.areTasksDone(player.server, player.getUUID(), quest));
    }

    /** Whether the shared task takes only what each player made with his own hands ({@code made_by_self}). */
    private static boolean madeBySelf(Quest quest, int task) {
        return quest.tasks().get(task).def() instanceof DeliverTask d && d.madeBySelf();
    }

    /**
     * Consumes exactly the accepted amount. A {@code made_by_self} task takes no more than the player's made-by-hand
     * credit for the stack's item and uses it up, as the giver's Deliver button does ({@link DeliverTask#take}).
     * Rejected stacks and excess stay in the caller's hand.
     */
    public static int deliver(ServerPlayer player, String id, int task, ItemStack stack, int max) {
        Quest quest = Quests.book().quest(id);
        if (quest == null || task < 0 || task >= quest.tasks().size() || !is(quest, task)
                || !eligible(player, quest, task) || !matcher(quest, task).matches(stack)) return 0;
        long missing = target(player.server, quest, task) - QuestStates.progress(player.server, player.getUUID(), quest, task);
        int amount = (int) Math.min(Math.min(stack.getCount(), Math.max(0, max)), Math.max(0, missing));
        // made_by_self: each player pours in only what his own hands made, the rest stays with him
        ResourceLocation made = madeBySelf(quest, task) ? BuiltInRegistries.ITEM.getKey(stack.getItem()) : null;
        if (made != null) amount = (int) Math.min(amount, QuestStates.made(player, made));
        if (amount == 0) return 0;
        if (made != null) QuestStates.useMade(player, made, amount);
        ItemStack remainder = stack.getCraftingRemainingItem();
        ItemStack delivered = stack.copyWithCount(1);
        stack.shrink(amount);
        QuestItemSources.giveBack(player, delivered, remainder, amount);
        credit(player, quest, task, amount);
        return amount;
    }

    /** Records already removed items from QuestItemSources/hand-over stores. */
    public static void credit(ServerPlayer player, Quest quest, int task, long amount) {
        if (amount <= 0 || !is(quest, task) || !eligible(player, quest, task)) return;
        QuestProgress data = QuestProgress.get(player.server);
        PoolState pool = data.pools().get(quest.id());
        if (pool == null || !pool.targets.containsKey(task)) { activate(player.server, quest); pool = data.pools().get(quest.id()); }
        long before = pool.totals.getOrDefault(task, 0L);
        long accepted = Math.min(amount, Math.max(0, pool.targets.get(task) - before));
        if (accepted <= 0) return;
        pool.totals.put(task, before + accepted);
        pool.taskContributions.computeIfAbsent(task, k -> new TreeMap<>()).merge(player.getUUID(), accepted, Math::addExact);
        pool.contributions.merge(player.getUUID(), accepted, Math::addExact);
        pool.names.put(player.getUUID(), player.getGameProfile().getName());
        data.setDirty();
        QuestStates.syncPool(player.server, quest, pool);
        JournalSync.markAll(player.server);
        NeoForge.EVENT_BUS.post(new PooledDeliveryChangedEvent(player.server, quest.id()));
        QuestRuntime.settleTogether(player.server);
    }

    /** The three biggest contributors of the run this owner works on; none for a run whose pool moved on. */
    public static List<String> contributors(MinecraftServer server, UUID owner, Quest quest) {
        PoolState pool = QuestProgress.get(server).pools().get(quest.id());
        if (pool == null || detached(server, quest, owner)) return List.of();
        return ranked(pool.contributions).stream().limit(3)
                .map(id -> pool.names.getOrDefault(id, id.toString()) + ": " + pool.contributions.get(id)).toList();
    }

    private static List<UUID> ranked(Map<UUID, Long> contributions) {
        return contributions.keySet().stream().filter(id -> contributions.get(id) > 0)
                .sorted(Comparator.<UUID>comparingLong(contributions::get).reversed().thenComparing(UUID::toString)).toList();
    }

    /** Floor each monetary share; all leftover units go to the largest contributor, UUID breaks ties. */
    public static Map<UUID, Integer> shares(int count, Map<UUID, Long> contributions) {
        List<UUID> ranked = ranked(contributions);
        if (ranked.isEmpty()) return Map.of();
        BigInteger sum = contributions.values().stream().map(BigInteger::valueOf).reduce(BigInteger.ZERO, BigInteger::add);
        Map<UUID, Integer> out = new LinkedHashMap<>();
        int remainder = count;
        for (UUID id : ranked) {
            int share = BigInteger.valueOf(count).multiply(BigInteger.valueOf(contributions.get(id))).divide(sum).intValueExact();
            out.put(id, share);
            remainder -= share;
        }
        out.merge(ranked.getFirst(), remainder, Integer::sum);
        return out;
    }

    /**
     * The first real completion of a run freezes allocations once; late acceptances get only normal quest rewards, and
     * who closes a run whose pool already moved on shares out nothing (that run was shared out when it closed).
     */
    public static void completed(MinecraftServer server, Quest quest, UUID owner) {
        if (!has(quest) || detached(server, quest, owner)) return;
        QuestProgress data = QuestProgress.get(server);
        PoolState pool = data.pools().get(quest.id());
        if (pool == null || pool.distributed) return;
        pool.distributed = true;
        List<UUID> ranked = ranked(pool.contributions);
        if (!ranked.isEmpty()) for (RewardDef reward : quest.poolRewards()) {
            if (reward instanceof ItemReward item && isCurrency(item)) {
                shares(item.count(), pool.contributions).forEach((id, count) -> {
                    if (count > 0) pool.pending.computeIfAbsent(id, k -> new ArrayList<>()).add(new ItemReward(item.item(), count));
                });
            } else pool.pending.computeIfAbsent(ranked.getFirst(), k -> new ArrayList<>()).add(reward);
        }
        data.setDirty();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) grantPending(player);
    }

    /**
     * Items of the {@code frontier_quests:currency} tag (filled by the mod that owns the money) are shared out by
     * contribution; any other pool reward goes whole to the biggest contributor.
     */
    public static final TagKey<Item> CURRENCY = TagKey.create(Registries.ITEM, FrontierQuests.id("currency"));

    private static boolean isCurrency(ItemReward item) {
        return BuiltInRegistries.ITEM.getHolder(item.item().id()).map(h -> h.is(CURRENCY)).orElse(false);
    }

    /** Also used at login and when a purse gains room; unpaid shares survive disconnects and full purses. */
    private static final Set<UUID> PAYING = new HashSet<>();

    public static void grantPending(ServerPlayer player) {
        if (!PAYING.add(player.getUUID())) return;
        QuestProgress data = QuestProgress.get(player.server);
        try {
            for (var entry : List.copyOf(data.pools().entrySet())) {
                Quest quest = Quests.book().quest(entry.getKey());
                List<RewardDef> rewards = quest == null ? null : entry.getValue().pending.remove(player.getUUID());
                if (rewards == null) continue;
                List<RewardDef> unpaid = new ArrayList<>();
                for (RewardDef reward : rewards) {
                    try {
                        if (!Rewards.grantPooled(player, quest, reward)) unpaid.add(reward);
                    } catch (RuntimeException e) {
                        dev.carb.frontierquests.FrontierQuests.LOGGER.error("Pooled reward of quest {} failed", quest.id(), e);
                        unpaid.add(reward);
                    }
                }
                if (!unpaid.isEmpty()) entry.getValue().pending.computeIfAbsent(player.getUUID(), k -> new ArrayList<>()).addAll(unpaid);
                data.setDirty();
            }
        } finally { PAYING.remove(player.getUUID()); }
    }
}
