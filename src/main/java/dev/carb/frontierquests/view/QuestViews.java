package dev.carb.frontierquests.view;

import dev.carb.frontierquests.api.RewardDef;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.match.ItemMatcher;
import dev.carb.frontierquests.api.match.RegistryMatcher;
import dev.carb.frontierquests.net.JournalSync;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestState;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.quest.QuestText;
import dev.carb.frontierquests.api.quest.QuestVariant;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.reward.ItemReward;
import dev.carb.frontierquests.api.reward.LootTableReward;
import dev.carb.frontierquests.api.reward.UnlockReward;
import dev.carb.frontierquests.api.reward.XpReward;
import dev.carb.frontierquests.runtime.Delivery;
import dev.carb.frontierquests.api.quest.Task;
import dev.carb.frontierquests.api.task.AdvancementTask;
import dev.carb.frontierquests.api.task.BiomeTask;
import dev.carb.frontierquests.api.task.BreakBlockTask;
import dev.carb.frontierquests.api.task.DimensionTask;
import dev.carb.frontierquests.api.task.StatTask;
import dev.carb.frontierquests.api.task.StructureTask;
import dev.carb.frontierquests.api.task.CheckmarkTask;
import dev.carb.frontierquests.api.task.CounterTask;
import dev.carb.frontierquests.api.task.CraftTask;
import dev.carb.frontierquests.api.task.DeliverTask;
import dev.carb.frontierquests.api.DeliveryTask;
import dev.carb.frontierquests.api.task.EntityAtTask;
import dev.carb.frontierquests.api.task.ItemTask;
import dev.carb.frontierquests.api.task.JoinTask;
import dev.carb.frontierquests.api.task.KillTask;
import dev.carb.frontierquests.api.task.LocationTask;
import dev.carb.frontierquests.api.task.PlaceBlockTask;
import dev.carb.frontierquests.api.task.QuestsTask;
import dev.carb.frontierquests.api.task.RegionTask;
import dev.carb.frontierquests.api.task.TalkTask;
import dev.carb.frontierquests.api.task.TradeTask;
import dev.carb.frontierquests.api.task.RestoreTask;
import dev.carb.frontierquests.api.task.SiteTask;
import dev.carb.frontierquests.api.task.TriggerTask;
import dev.carb.frontierquests.api.task.UseBlockTask;
import dev.carb.frontierquests.api.text.Markup;
import dev.carb.frontierquests.api.text.Texts;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import dev.carb.frontierquests.api.view.QuestDyn;
import dev.carb.frontierquests.api.view.QuestInfo;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.api.view.RewardInfo;
import dev.carb.frontierquests.api.view.TaskInfo;

/**
 * Builds the pages of quests for a player, for the journal ({@link JournalView}) and for another mod's NPC
 * window. Public building blocks:
 * <ul>
 *   <li>{@link #page}: one quest as the player sees it now (OFFERED, ACTIVE, COMPLETED or LOCKED), full text;</li>
 *   <li>{@link #forGiver}: the quests of a giver the player can accept or has active, as pages;</li>
 *   <li>{@link #markDirty}: tells the journal sync that something the player sees may have changed.</li>
 * </ul>
 * The static part of a page ({@link QuestInfo}) is built once per quest and kept until the quest book is
 * replaced; the player part ({@link QuestDyn}) is read from the state each time. Server thread only.
 */
public final class QuestViews {
    private static final class Cache {
        final QuestBook book;
        final ConcurrentHashMap<String, QuestInfo> full = new ConcurrentHashMap<>();
        final ConcurrentHashMap<String, QuestInfo> teasers = new ConcurrentHashMap<>();
        /** Pages with a description variant, by {@code <quest id>#<variant id>}. */
        final ConcurrentHashMap<String, QuestInfo> variants = new ConcurrentHashMap<>();

        Cache(QuestBook book) {
            this.book = book;
        }
    }

    private static volatile Cache cache = new Cache(Quests.book());
    private static final java.util.Map<String, java.util.function.BiFunction<ServerPlayer, QuestInfo, QuestInfo>> NOTES = new java.util.HashMap<>();

    /** Adds live diary notes to a page. The provider must reuse its result until its data or base page changes. */
    public static void registerNotes(String quest, java.util.function.BiFunction<ServerPlayer, QuestInfo, QuestInfo> provider) {
        NOTES.put(quest, provider);
    }

    /** The page of a quest for this player: the cached one, its description variant if one applies, then live notes. */
    static QuestInfo info(ServerPlayer player, Quest quest, boolean teaser) {
        if (teaser)
            return info(quest, true);
        QuestInfo base = variant(player, quest);
        if (dev.carb.frontierquests.api.PooledDelivery.has(quest)) {
            List<TaskInfo> tasks = new ArrayList<>(base.tasks());
            for (int i = 0; i < tasks.size(); i++)
                if (quest.tasks().get(i).pooled())
                    tasks.set(i, tasks.get(i).withPool(dev.carb.frontierquests.api.PooledDelivery.target(player.server, player.getUUID(), quest, i)));
            var cached = POOLED_PAGES.get(base);
            if (cached == null || !cached.tasks().equals(tasks)) {
                cached = base.withTasks(List.copyOf(tasks));
                POOLED_PAGES.put(base, cached);
            }
            base = cached;
        }
        var notes = NOTES.get(quest.id());
        return notes == null ? base : notes.apply(player, base);
    }

    /**
     * The full page with the first description variant whose condition holds for the player, or the base page. Each
     * variant's page is built once and cached like the base one, so the journal sync (which compares pages by
     * identity) sends a page again only when the variant changes.
     */
    private static QuestInfo variant(ServerPlayer player, Quest quest) {
        for (QuestVariant variant : quest.variants())
            if (variant.when().test(player))
                return cache().variants.computeIfAbsent(quest.id() + "#" + variant.id(),
                        k -> info(quest, false).withVariant(variant.id(), variant.description()));
        return info(quest, false);
    }

    private static final java.util.Map<QuestInfo, QuestInfo> POOLED_PAGES = new java.util.IdentityHashMap<>();

    private QuestViews() {}

    /** The pages are built again: a number they hold (the pieces of a restoration) changed. */
    public static void invalidate() {
        POOLED_PAGES.clear();
        cache = new Cache(Quests.book());
    }

    private static Cache cache() {
        Cache current = cache;
        QuestBook book = Quests.book();
        if (current.book != book) {
            POOLED_PAGES.clear();
            current = new Cache(book);
            cache = current;
        }
        return current;
    }

    // --- the API for other mods ---

    /**
     * The page of a quest as this player sees it now: status from the quest state (a repeatable that can be done
     * again is OFFERED), the progress, the pin. Full text and tasks whatever the status, so the NPC window can
     * show an OFFERED quest with its Accept button.
     */
    public static QuestView page(ServerPlayer player, Quest quest) {
        return new QuestView(info(player, quest, false), dyn(player, quest, QuestStates.status(player, quest), QuestProgress.get(player.server).pins(player.getUUID())));
    }

    /**
     * The quests of this giver the player can accept (OFFERED, including repeatables that are ready, but not those
     * taken at a block: {@code accept_at}; only the offers the giver shows now in front, {@link QuestStates#offered}: of
     * the new ones one per colour of the mark, none of a line while a quest of that line is under way with the giver,
     * and with {@link dev.carb.frontierquests.api.OfferLines} on only the first new offer of each line) and
     * the ones they have active, as pages, in the order of the quest book. The offers waiting behind are
     * {@link #waitingForGiver}. A page shown by either can always be accepted ({@link QuestStates#reachableNow}).
     */
    public static List<QuestView> forGiver(ServerPlayer player, String giverId) {
        QuestProgress progress = QuestProgress.get(player.server);
        List<Quest> quests = new ArrayList<>();
        List<QuestStatus> statuses = new ArrayList<>();
        for (Quest quest : Quests.book().byGiver(giverId)) {
            QuestStatus status = QuestStates.status(player, progress, quest);
            if (status == QuestStatus.OFFERED && !quest.acceptedAtBlock() || status == QuestStatus.ACTIVE) {
                quests.add(quest);
                statuses.add(status);
            }
        }
        // a stand-in shows the quests of an absent giver the player already took, and offers only those handed over to it
        for (String absent : dev.carb.frontierquests.api.Givers.absentFor(giverId))
            for (Quest quest : Quests.book().byGiver(absent)) {
                QuestStatus status = QuestStates.status(player, progress, quest);
                if (status == QuestStatus.ACTIVE
                        || status == QuestStatus.OFFERED && !quest.acceptedAtBlock()
                        && dev.carb.frontierquests.api.Givers.handedOver(quest)) {
                    quests.add(quest);
                    statuses.add(status);
                }
            }
        java.util.Set<Quest> shown = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        shown.addAll(QuestStates.offered(player, giverId));
        List<String> pins = progress.pins(player.getUUID());
        List<QuestView> out = new ArrayList<>();
        for (int i = 0; i < quests.size(); i++) {
            Quest quest = quests.get(i);
            QuestStatus status = statuses.get(i);
            if (status == QuestStatus.ACTIVE || shown.contains(quest))
                out.add(new QuestView(info(player, quest, false), dyn(player, quest, status, pins)));
        }
        return ordered(out);
    }

    /**
     * The offers of this giver waiting behind those in front, as pages, the freshest first: the talk
     * presents them one at a time with «Anything else?».
     */
    public static List<QuestView> waitingForGiver(ServerPlayer player, String giverId) {
        List<Quest> waiting = QuestStates.waiting(player, giverId);
        if (waiting.isEmpty())
            return List.of();
        List<QuestView> out = new ArrayList<>(waiting.size());
        for (Quest quest : waiting)
            out.add(new QuestView(info(player, quest, false), dyn(player, quest, QuestStatus.OFFERED, List.of())));
        return out;
    }

    /**
     * The giver's quests in order: the missions of the story always on top, then
     * the other quests by kind, as in the journal's parts (the lines of work, then the collections, then the repeatable
     * ones); in each kind each line together, the lines with a quest under way first, and inside a line the ones under
     * way (the pinned one on top) before the ones to accept, then the order of the quest book. The sort is stable.
     */
    private static List<QuestView> ordered(List<QuestView> views) {
        java.util.Map<String, Integer> lineOrder = new java.util.HashMap<>();
        for (QuestView v : views)   // the lines with something under way first, then the others, each in book order
            if (v.dyn().status() == QuestStatus.ACTIVE)
                lineOrder.putIfAbsent(line(v), lineOrder.size());
        for (QuestView v : views)
            lineOrder.putIfAbsent(line(v), lineOrder.size());
        List<QuestView> sorted = new ArrayList<>(views);
        sorted.sort(java.util.Comparator
                .comparingInt(QuestViews::kind)
                .thenComparingInt(v -> lineOrder.get(line(v)))
                .thenComparingInt(v -> v.dyn().status() == QuestStatus.ACTIVE ? 0 : 1)
                .thenComparingInt(v -> v.dyn().pinned() ? 0 : 1));
        return sorted;
    }

    /**
     * The kind of a giver's quest, in the order of its window: the story (a mission for this player; the {@code main} field without a story), work, collection, repeatable (daily).
     */
    private static int kind(QuestView v) {
        QuestInfo info = v.info();
        return v.dyn().mission() ? 0 : info.collection() ? 2 : info.repeatable() ? 3 : 1;
    }

    /** The quest's line (the book's; the id's first part if the book has lost it). */
    private static String line(QuestView v) {
        Quest quest = Quests.book().quest(v.info().id());
        if (quest != null)
            return quest.line().toString();
        String id = v.info().id();
        int slash = id.indexOf('/');
        return slash < 0 ? id : id.substring(0, slash);
    }

    /** The journal is re-sent to the player (at most once per tick) if anything they see differs from what they have. */
    public static void markDirty(ServerPlayer player) {
        JournalSync.markDirty(player);
    }

    // --- building blocks shared with the journal ---

    /** The player-independent part of a quest's page (cached); a teaser has the title only (a collection piece also its subtitle). */
    static QuestInfo info(Quest quest, boolean teaser) {
        Cache c = cache();
        return (teaser ? c.teasers : c.full).computeIfAbsent(quest.id(), id -> build(quest, teaser));
    }

    static QuestDyn dyn(ServerPlayer player, Quest quest, QuestStatus status, List<String> pins) {
        QuestState state = QuestStates.state(player, quest);
        int tasks = quest.tasks().size();
        boolean active = status == QuestStatus.ACTIVE;
        boolean done = status == QuestStatus.COMPLETED;
        long[] progress = new long[active || done ? tasks : 0];
        if (state != null && (active || done))
            for (int i = 0; i < tasks; i++)
                progress[i] = done ? dev.carb.frontierquests.api.PooledDelivery.target(player.server, player.getUUID(), quest, i) : QuestStates.progress(player.server, player.getUUID(), quest, i);
        long wait = state != null && state.isCompleted() ? QuestStates.repeatWait(player, quest) : 0;
        List<String> waiting = active && quest.together() ? dev.carb.frontierquests.runtime.Together.missing(player.server, quest).stream()
                .map(dev.carb.frontierquests.api.quest.ColonyMember::name).toList() : List.of();
        return new QuestDyn(status, state == null ? 0 : state.completions(), wait, active && pins.contains(quest.id()), progress,
                waiting, dev.carb.frontierquests.api.PooledDelivery.contributors(player.server, player.getUUID(), quest),
                active ? dev.carb.frontierquests.api.Deadlines.lastDay(player, quest.id()) : -1,
                QuestStates.isMission(player, quest), answers(state, active), needs(player, quest, active), List.of(), false,
                !waiting.isEmpty() && dev.carb.frontierquests.runtime.Together.canGoAhead(player, quest));
    }

    /** What the open site tasks still wait to be brought, the same for everybody on the site. */
    private static List<dev.carb.frontierquests.api.view.QuestNeed> needs(ServerPlayer player, Quest quest, boolean active) {
        if (!active || !dev.carb.frontierquests.runtime.SiteNeeds.any())
            return List.of();
        List<dev.carb.frontierquests.api.view.QuestNeed> out = null;
        for (int i = 0; i < quest.tasks().size(); i++) {
            if (!(quest.tasks().get(i).def() instanceof dev.carb.frontierquests.api.task.SiteTask task)
                    || QuestStates.isTaskDone(player.server, player.getUUID(), quest, i))
                continue;
            if (out == null)
                out = new ArrayList<>();
            dev.carb.frontierquests.runtime.SiteNeeds.add(task, i, out);
        }
        return out == null || out.isEmpty() ? List.of() : List.copyOf(out);
    }

    /** What townsfolk answered about the quest, while it is under way (gone once it is completed). */
    private static List<dev.carb.frontierquests.api.view.QuestAnswer> answers(QuestState state, boolean active) {
        if (state == null || !active || state.answers().isEmpty())
            return List.of();
        List<dev.carb.frontierquests.api.view.QuestAnswer> out = new ArrayList<>();
        state.answers().forEach((task, a) -> out.add(new dev.carb.frontierquests.api.view.QuestAnswer(task, a.who(), a.line())));
        return List.copyOf(out);
    }

    /** The quest's place in the guide line, or -1 when it is not a guide quest. */
    private static int guidePlace(Quest quest) {
        if (!quest.guide())
            return -1;
        QuestLine line = Quests.book().line(quest.line());
        return line == null ? 0 : Math.max(0, line.quests().stream().map(Quest::id).toList().indexOf(quest.id()));
    }

    private static QuestInfo build(Quest quest, boolean teaser) {
        String keyBase = QuestText.base(quest.line(), quest.id());
        ItemStack icon = quest.icon().map(spec -> spec.toStack(1)).orElse(ItemStack.EMPTY);
        if (teaser)   // a piece of a collection keeps its subtitle (where to look comes with the album's hints)
            return new QuestInfo(quest.id(), keyBase, quest.giver(), quest.main(), quest.hasStart(), quest.isRepeatable(), true,
                    quest.title(), quest.collection() ? quest.subtitle() : "", "", icon, List.of(), List.of(), quest.taskMode() == Quest.TaskMode.SEQUENCE, "", quest.together())
                    .withCollection(quest.collection()).withGuide(guidePlace(quest));
        List<TaskInfo> tasks = new ArrayList<>();
        for (int i = 0; i < quest.tasks().size(); i++)
            tasks.add(task(quest, i));
        List<RewardInfo> rewards = new ArrayList<>();
        for (RewardDef reward : quest.rewards())
            reward(reward).ifPresent(rewards::add);
        return new QuestInfo(quest.id(), keyBase, quest.giver(), quest.main(), quest.hasStart(), quest.isRepeatable(), false,
                quest.title(), quest.subtitle(), quest.description(), icon, List.copyOf(tasks), List.copyOf(rewards),
                quest.taskMode() == Quest.TaskMode.SEQUENCE, quest.hud(), quest.together()).withCollection(quest.collection()).withGuide(guidePlace(quest))
                .withFixed(quest.fixed()).withAllTasks(quest.showAllTasks()).withFinale(quest.taskMode() == Quest.TaskMode.FINALE)
                .withChoice(choice(quest, keyBase));
    }

    /** The choice the quest is one answer of, with its answer ({@code choice_label}); empty for most quests. */
    private static Optional<dev.carb.frontierquests.api.view.ChoiceInfo> choice(Quest quest, String keyBase) {
        dev.carb.frontierquests.api.quest.QuestChoice choice = cache().book.choiceOf(quest.id());
        if (choice == null)
            return Optional.empty();
        ItemStack icon = choice.icon().map(spec -> spec.toStack(1)).orElse(ItemStack.EMPTY);
        return Optional.of(new dev.carb.frontierquests.api.view.ChoiceInfo(choice.id(),
                QuestText.choiceBase(quest.line(), choice.id()), choice.title(), choice.subtitle(), choice.description(), icon,
                QuestText.field(keyBase, QuestText.FIELD_CHOICE_LABEL), quest.choiceLabel()));
    }

    // --- tasks ---

    private static TaskInfo task(Quest quest, int index) {
        Task task = quest.tasks().get(index);
        TaskInfo info = baseTask(quest, index).withHud(task.hud());
        if (task.icon().isPresent() && info.icon().isEmpty())   // the quest's own choice of icon for a task with none
            info = info.withIcon(task.icon().get().toStack(1));
        return task.secret() ? info.hidingItem() : info;
    }

    private static TaskInfo baseTask(Quest quest, int index) {
        TaskDef def = quest.tasks().get(index).def();
        Optional<String> title = quest.tasks().get(index).title();
        long target = def.target();
        String giver = quest.giver().orElse("");
        boolean deliverable = Delivery.isDeliverable(quest, index);
        TaskInfo.DeliverMode mode = !deliverable ? TaskInfo.DeliverMode.NONE
                : Delivery.consumes(quest, index) ? TaskInfo.DeliverMode.TAKEN : TaskInfo.DeliverMode.SHOWN;
        Optional<BlockPos> none = Optional.empty();
        if (def instanceof ItemTask t)
            return itemTask(deliverable ? TaskInfo.Kind.DELIVER : TaskInfo.Kind.ITEM, t.item(), target, title, deliverable ? giver : "", mode);
        if (def instanceof DeliverTask t)   // to its own giver if it names one
            return itemTask(TaskInfo.Kind.DELIVER, t.matchingItems(), target, title, Delivery.recipient(quest, index).orElse(""), mode)
                    .withOrNpc(t.orGiver());
        if (def instanceof DeliveryTask t)
            return new TaskInfo(TaskInfo.Kind.DELIVER, target, title, t.icon(), t.subject(),
                    Delivery.recipient(quest, index).orElse(""), none, mode).withOrNpc(t.orGiver());
        if (def instanceof CraftTask t)
            return itemTask(TaskInfo.Kind.CRAFT, t.item(), target, title, "", mode);
        if (def instanceof TradeTask t)
            return itemTask(t.selling() ? TaskInfo.Kind.SELL : TaskInfo.Kind.BUY, t.item(), target, title, "", mode);
        if (def instanceof TalkTask t)
            return plain(TaskInfo.Kind.TALK, target, title, Component.empty(), t.giver(), none).withOrNpc(t.orGiver());
        if (def instanceof LocationTask t)
            return plain(TaskInfo.Kind.LOCATION, target, title, Component.empty(), "", Optional.of(t.pos()));
        if (def instanceof JoinTask)
            return plain(TaskInfo.Kind.JOIN, target, title, Component.empty(), "", none);
        if (def instanceof CheckmarkTask)
            return plain(TaskInfo.Kind.CHECKMARK, target, title, Component.empty(), "", none);
        if (def instanceof QuestsTask)
            return plain(TaskInfo.Kind.QUESTS, target, title, Component.empty(), "", none);
        if (def instanceof CounterTask t)
            return plain(TaskInfo.Kind.COUNTER, target, title, Component.literal(Texts.prettify(t.id().getPath())), "", none);
        if (def instanceof RestoreTask)
            return plain(TaskInfo.Kind.RESTORE, target, title, Component.empty(), "", none);
        if (def instanceof SiteTask)
            return plain(TaskInfo.Kind.SITE, target, title, Component.empty(), "", none);
        if (def instanceof TriggerTask t)
            return plain(TaskInfo.Kind.TRIGGER, target, title, Component.literal(Texts.prettify(t.id().getPath())), "", none);
        if (def instanceof RegionTask t)
            return plain(TaskInfo.Kind.REGION, target, title, Component.literal(Texts.prettify(t.id())), "", none);
        if (def instanceof UseBlockTask t) {
            Named n = block(t.block());
            return n.info(TaskInfo.Kind.USE_BLOCK, target, title, t.pos());
        }
        if (def instanceof BreakBlockTask t) {
            Named n = block(t.block());
            return n.info(TaskInfo.Kind.BREAK_BLOCK, target, title, none);
        }
        if (def instanceof PlaceBlockTask t) {
            Named n = block(t.block());
            return n.info(TaskInfo.Kind.PLACE_BLOCK, target, title, none);
        }
        if (def instanceof KillTask t) {
            Named n = entity(t.entity());
            return n.info(TaskInfo.Kind.KILL, target, title, none);
        }
        if (def instanceof EntityAtTask t) {
            Named n = entity(t.entity());
            BlockPos mid = new BlockPos((t.area().min().getX() + t.area().max().getX()) / 2,
                    (t.area().min().getY() + t.area().max().getY()) / 2, (t.area().min().getZ() + t.area().max().getZ()) / 2);
            return n.info(TaskInfo.Kind.ENTITY_AT, target, title, Optional.of(mid));
        }
        if (def instanceof BiomeTask t)
            return sign(quest, index, TaskInfo.Kind.BIOME, biomeName(t.biome()), new ItemStack(Items.SPYGLASS));
        if (def instanceof StructureTask t)
            return sign(quest, index, TaskInfo.Kind.STRUCTURE, t.structure().isTag()
                    ? tagName("worldgen.structure", t.structure().tag().location())
                    : placeName("structure", t.structure().id()), new ItemStack(Items.COMPASS));
        if (def instanceof DimensionTask t)
            return sign(quest, index, TaskInfo.Kind.DIMENSION, placeName("dimension", t.dimension().location()), dimensionIcon(t.dimension()));
        if (def instanceof AdvancementTask t)
            return advancementTask(quest, index, t);
        if (def instanceof StatTask t)
            return statTask(quest, index, t);
        // a task type of another mod: the quest should give it a title; until then its type's name
        return plain(TaskInfo.Kind.OTHER, target, title, Component.literal(Texts.prettify(def.type().id().getPath())), "", none);
    }

    private static TaskInfo plain(TaskInfo.Kind kind, long target, Optional<String> title, Component subject, String npc,
                                  Optional<BlockPos> pos) {
        return new TaskInfo(kind, target, title, ItemStack.EMPTY, subject, npc, pos, TaskInfo.DeliverMode.NONE);
    }

    /**
     * A task about no item, with one drawn beside it all the same: the quest's own {@code icon}, else {@code usual}. The
     * hover of the icon says the name of the thing, not of the item.
     */
    private static TaskInfo sign(Quest quest, int index, TaskInfo.Kind kind, Component name, ItemStack usual) {
        Task task = quest.tasks().get(index);
        ItemStack icon = task.icon().map(spec -> spec.toStack(1)).filter(stack -> !stack.isEmpty()).orElse(usual);
        TaskInfo info = plain(kind, task.def().target(), task.title(), colored(name), "", Optional.empty());
        return icon.isEmpty() ? info : info.withIcon(icon).withIconName(name);
    }

    /** A biome by its vanilla translation; a tag like {@code is_forest} by its name without the "is". */
    private static Component biomeName(RegistryMatcher<Biome> matcher) {
        if (!matcher.isTag())
            return placeName("biome", matcher.id());
        ResourceLocation tag = matcher.tag().location();
        String last = tag.getPath().substring(tag.getPath().lastIndexOf('/') + 1);
        return Component.translatableWithFallback("tag.worldgen.biome." + tag.getNamespace() + "." + tag.getPath().replace('/', '.'),
                Texts.prettify(last.startsWith("is_") ? last.substring(3) : last));
    }

    /** {@code <kind>.<ns>.<path>} if a language has it, as for the vanilla biomes; else the id made readable. */
    private static Component placeName(String kind, ResourceLocation id) {
        return Component.translatableWithFallback(kind + "." + id.getNamespace() + "." + id.getPath().replace('/', '.'),
                Texts.prettify(id.getPath().substring(id.getPath().lastIndexOf('/') + 1)));
    }

    private static ItemStack dimensionIcon(ResourceKey<Level> dimension) {
        return new ItemStack(dimension.equals(Level.OVERWORLD) ? Items.GRASS_BLOCK : dimension.equals(Level.NETHER) ? Items.NETHERRACK
                : dimension.equals(Level.END) ? Items.END_STONE : Items.ENDER_PEARL);
    }

    /** An advancement by its own title and icon; one without them (or unknown) by its id. */
    private static TaskInfo advancementTask(Quest quest, int index, AdvancementTask task) {
        var server = ServerLifecycleHooks.getCurrentServer();
        var holder = server == null ? null : server.getAdvancements().get(task.advancement());
        var display = holder == null ? null : holder.value().display().orElse(null);
        return display == null
                ? sign(quest, index, TaskInfo.Kind.ADVANCEMENT, placeName("advancement", task.advancement()), ItemStack.EMPTY)
                : sign(quest, index, TaskInfo.Kind.ADVANCEMENT, display.getTitle(), display.getIcon().copy());
    }

    /** A statistic as the Statistics screen names it: "Jumps", or "Times Mined: Stone" with the block's icon. */
    private static TaskInfo statTask(Quest quest, int index, StatTask task) {
        var stat = task.stat().resolve().orElse(null);
        Object value = stat == null ? null : stat.getValue();
        Named thing = value instanceof Block block ? new Named(block.getName(), new ItemStack(block))
                : value instanceof Item item ? new Named(item.getDescription(), new ItemStack(item))
                : value instanceof EntityType<?> type ? new Named(type.getDescription(),
                        SpawnEggItem.byId(type) == null ? ItemStack.EMPTY : new ItemStack(SpawnEggItem.byId(type))) : null;
        if (thing != null)
            return sign(quest, index, TaskInfo.Kind.STAT, Component.empty().append(stat.getType().getDisplayName())
                    .append(": ").append(thing.name()), thing.icon());
        ResourceLocation id = task.stat().value();
        return sign(quest, index, TaskInfo.Kind.STAT, placeName("stat", id), ItemStack.EMPTY);
    }

    private static TaskInfo itemTask(TaskInfo.Kind kind, ItemMatcher matcher, long target, Optional<String> title, String npc,
                                     TaskInfo.DeliverMode mode) {
        ItemStack stack = stackOf(matcher);
        Component subject;
        if (stack.isEmpty())
            subject = Component.literal(matcher.item().toString());
        else if (matcher.item().isTag())
            subject = tagName("item", matcher.item().tag().location()).withStyle(Style.EMPTY.withColor(Markup.ITEM_COLOR)
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(stack))));
        else
            subject = Markup.itemName(stack, 1);
        // only the item and deliver tasks say which stacks count: the client marks them in tooltips
        Optional<ItemMatcher> match = kind == TaskInfo.Kind.ITEM || kind == TaskInfo.Kind.DELIVER ? Optional.of(matcher) : Optional.empty();
        TaskInfo info = new TaskInfo(kind, target, title, stack, subject, npc, Optional.empty(), mode, match);
        // a tag's icon is its first item: the hover says the tag's name instead
        return !stack.isEmpty() && matcher.item().isTag() ? info.withIconName(tagName("item", matcher.item().tag().location())) : info;
    }

    /** The item (or the first of the tag) with its required components; empty if it does not exist. */
    private static ItemStack stackOf(ItemMatcher matcher) {
        RegistryMatcher<Item> item = matcher.item();
        Optional<Holder<Item>> holder;
        if (item.isTag())
            holder = BuiltInRegistries.ITEM.getTag(item.tag()).flatMap(set -> set.stream().findFirst());
        else
            holder = BuiltInRegistries.ITEM.getHolder(item.id()).map(h -> (Holder<Item>) h);
        if (holder.isEmpty() || holder.get().value() == Items.AIR)
            return ItemStack.EMPTY;
        return item.isTag() ? new ItemStack(holder.get()) : new ItemStack(holder.get(), 1, matcher.components());
    }

    /** @param iconName the hover of the icon when it is not the item's tooltip (a tag, a creature); null otherwise */
    private record Named(Component name, ItemStack icon, @org.jetbrains.annotations.Nullable Component iconName) {
        Named(Component name, ItemStack icon) {
            this(name, icon, null);
        }

        TaskInfo info(TaskInfo.Kind kind, long target, Optional<String> title, Optional<BlockPos> pos) {
            TaskInfo info = new TaskInfo(kind, target, title, icon, name, "", pos, TaskInfo.DeliverMode.NONE);
            return iconName == null ? info : info.withIconName(iconName);
        }
    }

    private static Named block(RegistryMatcher<Block> matcher) {
        if (matcher.isTag()) {
            ItemStack first = BuiltInRegistries.BLOCK.getTag(matcher.tag()).stream().flatMap(set -> set.stream())
                    .filter(h -> h.value().asItem() != Items.AIR).findFirst().map(h -> new ItemStack(h.value())).orElse(ItemStack.EMPTY);
            Component tag = tagName("block", matcher.tag().location());
            return new Named(colored(tag), first, first.isEmpty() ? null : tag);
        }
        Block block = BuiltInRegistries.BLOCK.getOptional(matcher.id()).orElse(Blocks.AIR);
        if (block == Blocks.AIR)
            return new Named(Component.literal(matcher.id().toString()), ItemStack.EMPTY);
        return new Named(colored(block.getName()), block.asItem() == Items.AIR ? ItemStack.EMPTY : new ItemStack(block));
    }

    private static Named entity(RegistryMatcher<EntityType<?>> matcher) {
        if (matcher.isTag())
            return new Named(colored(tagName("entity_type", matcher.tag().location())), ItemStack.EMPTY);
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(matcher.id()).orElse(null);
        if (type == null)
            return new Named(Component.literal(matcher.id().toString()), ItemStack.EMPTY);
        SpawnEggItem egg = SpawnEggItem.byId(type);
        return new Named(colored(type.getDescription()), egg == null ? ItemStack.EMPTY : new ItemStack(egg),
                egg == null ? null : type.getDescription());
    }

    private static Component colored(Component name) {
        return name.copy().withStyle(Style.EMPTY.withColor(Markup.ITEM_COLOR));
    }

    /** A tag's name: its translation if the lang has one ({@code tag.item.minecraft.planks}), else its path made readable. */
    private static net.minecraft.network.chat.MutableComponent tagName(String registry, ResourceLocation tag) {
        String last = tag.getPath().substring(tag.getPath().lastIndexOf('/') + 1);
        return Component.translatableWithFallback("tag." + registry + "." + tag.getNamespace() + "." + tag.getPath().replace('/', '.'),
                Texts.prettify(last));
    }

    // --- rewards ---

    private static Optional<RewardInfo> reward(RewardDef def) {
        if (def instanceof ItemReward item) {
            ItemStack stack = item.item().toStack(item.count());
            return stack.isEmpty() ? Optional.empty() : Optional.of(RewardInfo.item(stack));
        }
        if (def instanceof XpReward xp)
            return Optional.of(RewardInfo.text(Component.translatable(xp.levels() ? "frontier_quests.reward.levels" : "frontier_quests.reward.xp",
                    Texts.number(xp.amount()))));
        if (def instanceof LootTableReward)
            return Optional.of(RewardInfo.text(Component.translatable("frontier_quests.reward.loot")));
        if (def instanceof UnlockReward unlock)
            return Optional.of(RewardInfo.text(Component.translatable("frontier_quests.reward.unlock", unlock.itemNames())));
        return Optional.empty(); // commands and triggers are plumbing, not something to show
    }
}
