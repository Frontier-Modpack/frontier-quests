package dev.carb.frontierquests.gametest;

import com.mojang.authlib.GameProfile;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import dev.carb.frontierquests.api.GiverInfo;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.event.QuestCompletedEvent;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.AbandonResult;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.ActiveTasks;
import dev.carb.frontierquests.runtime.Delivery;
import dev.carb.frontierquests.runtime.QuestRuntime;
import dev.carb.frontierquests.api.task.CounterTask;
import dev.carb.frontierquests.api.task.ItemTask;
import dev.carb.frontierquests.api.task.LocationTask;
import dev.carb.frontierquests.api.task.TalkTask;
import dev.carb.frontierquests.api.task.TriggerTask;
import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreAccess;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import dev.carb.frontierquests.api.quest.DeliverResult;
import dev.carb.frontierquests.api.quest.GiveResult;

/**
 * The quest runtime (F1c): the index of active tasks, join/talk/location/item/deliver/trigger/counter/quests
 * tasks, start triggers, rewards, and the public API. Quests are in test_runtime.json. Every test uses its own
 * fake players; items and the 10-tick step are driven by hand ({@link QuestRuntime#tick}), since fake players
 * are not in the player list.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class RuntimeGameTests {
    private static final String R = "test_runtime/";
    private static final String GIVER = "test_rt_npc";
    private static final FrontierQuestsApi API = FrontierQuestsApi.get();
    private static final List<QuestCompletedEvent> COMPLETED = new CopyOnWriteArrayList<>();

    static {
        NeoForge.EVENT_BUS.addListener(QuestCompletedEvent.class, COMPLETED::add);
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "rt-" + name));
        p.setPos(helper.absoluteVec(new Vec3(1, 2, 1)));
        return p;
    }

    private static MinecraftServer server(GameTestHelper helper) {
        return helper.getLevel().getServer();
    }


    private static Quest quest(String id) {
        Quest quest = Quests.book().quest(R + id);
        if (quest == null)
            throw new GameTestAssertException("quest " + id + " did not load");
        return quest;
    }

    private static void accept(GameTestHelper helper, ServerPlayer p, String id) {
        helper.assertValueEqual(QuestStates.accept(p, R + id), AcceptResult.OK, "accept " + id);
    }

    private static void assertStatus(GameTestHelper helper, ServerPlayer p, String id, QuestStatus expected) {
        helper.assertValueEqual(QuestStates.status(p, R + id), expected, id + " for " + p.getGameProfile().getName());
    }

    private static void give(ServerPlayer p, Item item, int n) {
        p.getInventory().add(new ItemStack(item, n));
    }

    private static int count(ServerPlayer p, Item item) {
        return p.getInventory().countItem(item);
    }

    private static void takeAll(ServerPlayer p, Item item) {
        p.getInventory().clearOrCountMatchingItems(s -> s.is(item), -1, p.inventoryMenu.getCraftSlots());
    }

    private static void step(GameTestHelper helper, int tick, ServerPlayer... players) {
        QuestRuntime.tick(server(helper), List.of(players), tick);
    }

    private static long progress(GameTestHelper helper, ServerPlayer p, String id, int task) {
        return QuestStates.progress(server(helper), p.getUUID(), quest(id), task);
    }

    /** Whether the index holds a location task of this owner whose box contains the position. */
    private static boolean locationOf(ActiveTasks idx, UUID owner, BlockPos pos) {
        boolean[] found = {false};
        idx.locationsAt(Level.OVERWORLD, pos, e -> found[0] |= e.owner().equals(owner));
        return found[0];
    }

    /** Counters are saved with the world, which the game test server keeps between runs: start from zero. */
    private static void resetCounters(String... ids) {
        for (String id : ids)
            API.setCounter(id, 0);
    }

    private static void fire(ServerPlayer p, String trigger) {
        API.trigger(p, "test_rt:" + trigger);
    }

    // --- the index ---

    /** The index follows accept, abandon, complete, merge and a rebuild; with nothing active an event does nothing. */
    @GameTest(template = "empty")
    public static void indexFollowsActiveQuests(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            MinecraftServer server = server(helper);
            UUID owner = a.getUUID();
            ActiveTasks idx = QuestRuntime.index(server);
            helper.assertTrue(idx.entries(TriggerTask.TYPE, owner).isEmpty(), "nothing indexed for a new player");
            TaskType<?> nobodyWaits = new TaskType<>(ResourceLocation.parse("test_rt:nothing"), MapCodec.unit(() -> new TalkTask("x")));
            helper.assertTrue(!idx.has(nobodyWaits), "a type no quest uses is not in the index");
            helper.assertTrue(!QuestRuntime.hit(a, nobodyWaits, d -> true, 1), "an event nobody waits for moves nothing");
            helper.assertTrue(!QuestRuntime.hit(a, TriggerTask.TYPE, d -> true, 1), "a player with no active task moves nothing");
            helper.assertTrue(QuestProgress.get(server).owner(owner) == null, "and stores nothing");

            accept(helper, a, "trig_q");
            helper.assertTrue(QuestRuntime.index(server) == idx, "the index is kept, not rebuilt, on accept");
            helper.assertValueEqual(idx.entries(TriggerTask.TYPE, owner).stream().map(e -> e.quest().id()).toList(), List.of(R + "trig_q"), "indexed");
            helper.assertValueEqual(QuestStates.abandon(a, R + "trig_q"), AbandonResult.OK, "abandon");
            helper.assertTrue(idx.entries(TriggerTask.TYPE, owner).isEmpty(), "gone after abandon");
            accept(helper, a, "trig_q");
            fire(a, "ping");
            Delivery.deliver(a, "test_rt_npc", "test_runtime/trig_q");
            assertStatus(helper, a, "trig_q", QuestStatus.COMPLETED);
            helper.assertTrue(idx.entries(TriggerTask.TYPE, owner).isEmpty(), "gone after completion");

            // a rebuild from the stored states finds the quests that are still active
            accept(helper, a, "trig_q2");
            QuestRuntime.reset();
            ActiveTasks rebuilt = QuestRuntime.index(server);
            helper.assertTrue(rebuilt != idx, "rebuilt");
            helper.assertValueEqual(rebuilt.entries(TriggerTask.TYPE, owner).stream().map(e -> e.quest().id()).toList(), List.of(R + "trig_q2"), "rebuilt entries");
            fire(a, "ping2");
            Delivery.deliver(a, "test_rt_npc", "test_runtime/trig_q2");
            assertStatus(helper, a, "trig_q2", QuestStatus.COMPLETED);

            // location tasks are indexed per chunk, and removed with the quest
            BlockPos one = new BlockPos(300, 64, 300);
            BlockPos two = new BlockPos(336, 64, 300);
            BlockPos between = new BlockPos(310, 64, 300);
            accept(helper, a, "loc_two");
            helper.assertTrue(locationOf(rebuilt, owner, one) && locationOf(rebuilt, owner, two), "both areas indexed");
            helper.assertTrue(!rebuilt.mayHaveLocation(Level.OVERWORLD, between), "the chunk between has none");
            helper.assertValueEqual(QuestStates.abandon(a, R + "loc_two"), AbandonResult.OK, "abandon locations");
            helper.assertTrue(!locationOf(rebuilt, owner, one) && !locationOf(rebuilt, owner, two), "both gone");
        }
        helper.succeed();
    }

    // --- join ---

    /** The first login gives the End-of-the-Line style quest, already active, once; every player gets their own. */
    @GameTest(template = "empty")
    public static void firstLoginGivesJoinQuestOnce(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        ServerPlayer b = player(helper, "b");
        {
            assertStatus(helper, a, "eotl", QuestStatus.LOCKED);
            QuestRuntime.onLogin(a);
            helper.assertTrue(QuestProgress.get(server(helper)).hasJoined(a.getUUID()), "joined flag");
            assertStatus(helper, a, "eotl", QuestStatus.ACTIVE);
            fire(a, "eotl_done");
            assertStatus(helper, a, "eotl", QuestStatus.COMPLETED);
            QuestRuntime.onLogin(a);
            assertStatus(helper, a, "eotl", QuestStatus.COMPLETED); // not given again

            assertStatus(helper, b, "eotl", QuestStatus.LOCKED);
            QuestRuntime.onLogin(b);
            assertStatus(helper, b, "eotl", QuestStatus.ACTIVE); // b's own
            helper.assertValueEqual(Quests.book().quest(R + "eotl").start().size(), 1, "one start trigger");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void giverQuestWaitsForExplicitHandInEvenAfterLogin(GameTestHelper helper) {
        ServerPlayer a = player(helper, "report");
        ServerPlayer b = player(helper, "other");
        accept(helper, a, "trig_q");
        API.trigger(a, "test_rt:ping");
        assertStatus(helper, a, "trig_q", QuestStatus.ACTIVE);
        QuestRuntime.onLogin(a);
        assertStatus(helper, a, "trig_q", QuestStatus.ACTIVE);
        var previews = API.deliverPreview(a, GIVER);
        helper.assertTrue(previews.stream().anyMatch(p -> p.quest().id().equals(R + "trig_q") && p.tasks().isEmpty()),
                "ready report has a Deliver option without items");
        API.deliver(a, "another_giver", R + "trig_q");
        API.deliver(b, GIVER, R + "trig_q");
        assertStatus(helper, a, "trig_q", QuestStatus.ACTIVE);
        helper.assertTrue(API.deliver(a, GIVER, R + "trig_q").completed().size() == 1, "giver accepts report");
        helper.assertTrue(!API.deliver(a, GIVER, R + "trig_q").changed(), "report cannot pay twice");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void ownGiverTalkCompletesButAnotherNpcWaitsForTheReport(GameTestHelper helper) {
        ServerPlayer a = player(helper, "talk-report");
        accept(helper, a, "report_talk");
        API.talked(a, "another_giver");
        assertStatus(helper, a, "report_talk", QuestStatus.ACTIVE);
        API.talked(a, GIVER);
        assertStatus(helper, a, "report_talk", QuestStatus.COMPLETED);
        accept(helper, a, "talk_q");
        API.talked(a, "test_rt_target");
        assertStatus(helper, a, "talk_q", QuestStatus.ACTIVE);
        API.talked(a, GIVER);
        assertStatus(helper, a, "talk_q", QuestStatus.ACTIVE);
        API.deliver(a, GIVER, R + "talk_q");
        assertStatus(helper, a, "talk_q", QuestStatus.COMPLETED);
        helper.succeed();
    }

    // --- talk ---

    @GameTest(template = "empty")
    public static void talkTask(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        ServerPlayer b = player(helper, "b");
        {
            API.talked(a, "test_rt_target"); // before accepting: nothing counts
            accept(helper, a, "talk_q");
            helper.assertValueEqual(progress(helper, a, "talk_q", 0), 0L, "talking before accepting counted");
            API.talked(a, "someone_else");
            assertStatus(helper, a, "talk_q", QuestStatus.ACTIVE);
            API.talked(b, "test_rt_target"); // another player talking does not count for a
            assertStatus(helper, a, "talk_q", QuestStatus.ACTIVE);
            API.talked(a, "test_rt_target");
            Delivery.deliver(a, "test_rt_npc", "test_runtime/talk_q");
            assertStatus(helper, a, "talk_q", QuestStatus.COMPLETED);
            helper.assertTrue(COMPLETED.stream().anyMatch(e -> e.getQuest().id().equals(R + "talk_q") && e.getCompleter() == a), "a completed it");
        }
        helper.succeed();
    }

    // --- location ---

    @GameTest(template = "empty")
    public static void locationTask(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            accept(helper, a, "loc_q");
            accept(helper, a, "loc_nether");
            accept(helper, a, "loc_wide");
            a.setPos(100.5, 64, 100.5);
            step(helper, 10, a);
            // loc_q is done, in the overworld; the nether one is not
            Delivery.deliver(a, "test_rt_npc", "test_runtime/loc_q");
            assertStatus(helper, a, "loc_q", QuestStatus.COMPLETED);
            assertStatus(helper, a, "loc_nether", QuestStatus.ACTIVE);

            // radius 512 is too wide for the per-chunk index, but still found
            a.setPos(5400.5, 70, 4600.5);
            step(helper, 20, a);
            Delivery.deliver(a, "test_rt_npc", "test_runtime/loc_wide");
            assertStatus(helper, a, "loc_wide", QuestStatus.COMPLETED);
        }
        helper.succeed();
    }

    /**
     * A location step that waits for a change of the world ({@code after_town_change}): standing on the empty grass
     * does not count; once the change stands, the same visit does.
     */
    @GameTest(template = "empty")
    public static void locationWaitsForTownChange(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        var change = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("test_runtime", "stones_set");
        java.util.Set<net.minecraft.resources.ResourceLocation> applied = java.util.concurrent.ConcurrentHashMap.newKeySet();
        var previous = dev.carb.frontierquests.api.TownChangeState.provider();
        dev.carb.frontierquests.api.TownChangeState.provide((server, id) -> applied.contains(id) || previous.test(server, id));
        try {
            accept(helper, a, "loc_after_change");
            a.setPos(300.5, 64, 300.5);
            step(helper, 10, a);
            assertStatus(helper, a, "loc_after_change", QuestStatus.ACTIVE);
            helper.assertValueEqual(progress(helper, a, "loc_after_change", 0), 0L, "the visit before the change does not count");
            applied.add(change);
            step(helper, 20, a);
            Delivery.deliver(a, "test_rt_npc", "test_runtime/loc_after_change");
            assertStatus(helper, a, "loc_after_change", QuestStatus.COMPLETED);
        } finally {
            dev.carb.frontierquests.api.TownChangeState.provide(previous);
        }
        helper.succeed();
    }

    /**
     * {@code requires_change}: the quest after a stage stays locked while the stage is only done (its town change
     * earned, not yet laid), and is offered once the change stands; /fq validate names an id that is no change.
     */
    @GameTest(template = "empty")
    public static void requiresChangeWaitsForThePlacedChange(GameTestHelper helper) {
        ServerPlayer a = player(helper, "gate");
        var change = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("test_runtime", "gate_open");
        java.util.Set<net.minecraft.resources.ResourceLocation> applied = java.util.concurrent.ConcurrentHashMap.newKeySet();
        var previous = dev.carb.frontierquests.api.TownChangeState.provider();
        var previousKnown = dev.carb.frontierquests.api.TownChangeState.knownProvider();
        dev.carb.frontierquests.api.TownChangeState.provide((server, id) -> applied.contains(id) || previous.test(server, id));
        try {
            assertStatus(helper, a, "after_gate", QuestStatus.LOCKED);
            accept(helper, a, "gate_step");
            fire(a, "gate_step");
            Delivery.deliver(a, GIVER, R + "gate_step");
            assertStatus(helper, a, "gate_step", QuestStatus.COMPLETED);
            assertStatus(helper, a, "after_gate", QuestStatus.LOCKED);
            applied.add(change);
            assertStatus(helper, a, "after_gate", QuestStatus.OFFERED);
            dev.carb.frontierquests.api.TownChangeState.provideKnown(id -> !id.equals(change));
            helper.assertTrue(dev.carb.frontierquests.quest.QuestValidator.changeIssues(List.of(quest("after_gate"))).size() == 1,
                    "an unknown change is reported");
            dev.carb.frontierquests.api.TownChangeState.provideKnown(id -> true);
            helper.assertTrue(dev.carb.frontierquests.quest.QuestValidator.changeIssues(List.of(quest("after_gate"))).isEmpty(),
                    "a known change is not");
        } finally {
            dev.carb.frontierquests.api.TownChangeState.provide(previous);
            dev.carb.frontierquests.api.TownChangeState.provideKnown(previousKnown);
        }
        helper.succeed();
    }

    /** The box is the radius on every axis: 3 around 100 means 97..103, and the height counts. */
    @GameTest(template = "empty")
    public static void locationEdges(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            accept(helper, a, "loc_q");
            a.setPos(104.5, 64, 100.5);
            step(helper, 10, a);
            assertStatus(helper, a, "loc_q", QuestStatus.ACTIVE);
            a.setPos(100.5, 68, 100.5);
            step(helper, 20, a);
            assertStatus(helper, a, "loc_q", QuestStatus.ACTIVE);
            a.setPos(100.5, 61, 97.5);
            step(helper, 30, a);
            Delivery.deliver(a, "test_rt_npc", "test_runtime/loc_q");
            assertStatus(helper, a, "loc_q", QuestStatus.COMPLETED);
        }
        helper.succeed();
    }

    // --- item (state) ---

    /** Items are recounted when the inventory is marked changed and on the periodic sweep, and can go down. */
    @GameTest(template = "empty")
    public static void itemTaskGoesUpAndDown(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            accept(helper, a, "item_q");
            helper.assertValueEqual(progress(helper, a, "item_q", 0), 0L, "nothing carried");
            step(helper, 10, a); // the first look at this player
            give(a, Items.APPLE, 2);
            step(helper, 20, a); // no event, no change counter: not looked at
            helper.assertValueEqual(progress(helper, a, "item_q", 0), 0L, "the inventory was not scanned without a reason");
            QuestRuntime.markDirty(a);
            step(helper, 30, a);
            helper.assertValueEqual(progress(helper, a, "item_q", 0), 2L, "recounted when marked");
            takeAll(a, Items.APPLE);
            give(a, Items.APPLE, 1);
            QuestRuntime.markDirty(a);
            step(helper, 40, a);
            helper.assertValueEqual(progress(helper, a, "item_q", 0), 1L, "goes down again");
            give(a, Items.APPLE, 2);
            step(helper, 100, a); // the periodic sweep catches changes nobody announced
            Delivery.deliver(a, "test_rt_npc", "test_runtime/item_q");
            assertStatus(helper, a, "item_q", QuestStatus.COMPLETED);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void itemTaskCountsAtAcceptance(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            give(a, Items.GOLDEN_APPLE, 1);
            accept(helper, a, "item_have");
            Delivery.deliver(a, "test_rt_npc", "test_runtime/item_have");
            assertStatus(helper, a, "item_have", QuestStatus.COMPLETED); // no tick needed
        }
        helper.succeed();
    }

    /** An item quest counts what the player carries, not what another player carries. */
    @GameTest(template = "empty")
    public static void itemTaskIsThePlayersOwn(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        ServerPlayer b = player(helper, "b");
        {
            give(a, Items.COOKIE, 1);
            give(b, Items.COOKIE, 2);
            accept(helper, a, "item_team");
            helper.assertValueEqual(progress(helper, a, "item_team", 0), 1L, "only a's own cookies");
            give(b, Items.COOKIE, 1);
            QuestRuntime.markDirty(b);
            step(helper, 10, b);
            assertStatus(helper, a, "item_team", QuestStatus.ACTIVE);
            give(a, Items.COOKIE, 2);
            QuestRuntime.markDirty(a);
            step(helper, 20, a);
            Delivery.deliver(a, "test_rt_npc", "test_runtime/item_team");
            assertStatus(helper, a, "item_team", QuestStatus.COMPLETED);
            helper.assertTrue(COMPLETED.stream().anyMatch(e -> e.getQuest().id().equals(R + "item_team") && e.getCompleter() == a), "a completed it");
        }
        helper.succeed();
    }

    /** In a sequence a state task further on waits for the tasks before it, then counts what is already carried. */
    @GameTest(template = "empty")
    public static void itemTaskInASequence(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            give(a, Items.MELON_SLICE, 2);
            accept(helper, a, "item_seq");
            helper.assertValueEqual(progress(helper, a, "item_seq", 1), 0L, "not the current task yet");
            fire(a, "item_seq_go");
            Delivery.deliver(a, "test_rt_npc", "test_runtime/item_seq");
            assertStatus(helper, a, "item_seq", QuestStatus.COMPLETED);
        }
        helper.succeed();
    }

    // --- deliver ---

    @GameTest(template = "empty")
    public static void letterSignatureWaitsForReceiptDelivery(GameTestHelper helper) {
        ServerPlayer a = player(helper, "letter");
        {
            accept(helper, a, "letter");
            give(a, Items.PAPER, 1);
            API.deliver(a, GIVER);
            helper.assertValueEqual(count(a, Items.PAPER), 1, "receipt waits for the signature");
            fire(a, "signature");
            assertStatus(helper, a, "letter", QuestStatus.ACTIVE);
            helper.assertValueEqual(count(a, Items.COPPER_INGOT), 0, "signature pays nothing");
            API.deliver(a, "another_npc");
            assertStatus(helper, a, "letter", QuestStatus.ACTIVE);
            API.deliver(a, GIVER);
            assertStatus(helper, a, "letter", QuestStatus.COMPLETED);
            helper.assertValueEqual(count(a, Items.PAPER), 0, "giver keeps the receipt");
            helper.assertValueEqual(count(a, Items.COPPER_INGOT), 1, "paid on returning the receipt");
            give(a, Items.PAPER, 1);
            API.deliver(a, GIVER);
            helper.assertValueEqual(count(a, Items.COPPER_INGOT), 1, "a duplicate receipt never pays twice");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void deliverPartialAndComplete(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            accept(helper, a, "deliver_q");
            ActiveTasks idx = QuestRuntime.index(server(helper));
            helper.assertTrue(idx.entries(ItemTask.TYPE, a.getUUID()).isEmpty(), "a delivery is not watched as an item task");
            var pre = API.deliverPreview(a, GIVER);
            helper.assertValueEqual(pre.size(), 1, "one delivery quest");
            helper.assertTrue(pre.get(0).consume() && pre.get(0).tasks().get(0).have() == 0 && pre.get(0).tasks().get(0).target() == 8, "preview of nothing");

            give(a, Items.WHEAT_SEEDS, 8);
            QuestRuntime.markDirty(a);
            step(helper, 10, a);
            assertStatus(helper, a, "deliver_q", QuestStatus.ACTIVE); // carrying it all is not delivering it
            takeAll(a, Items.WHEAT_SEEDS);

            give(a, Items.WHEAT_SEEDS, 5);
            var preview = API.deliverPreview(a, GIVER);
            helper.assertTrue(preview.get(0).tasks().get(0).have() == 5 && preview.get(0).tasks().get(0).missing() == 8, "preview: 5 on me, 8 missing");
            helper.assertValueEqual(count(a, Items.WHEAT_SEEDS), 5, "preview takes nothing");
            DeliverResult first = API.deliver(a, GIVER);
            helper.assertTrue(first.changed() && first.completed().isEmpty(), "a first installment");
            helper.assertValueEqual(first.quests().get(0).tasks().get(0).taken(), 5L, "five taken");
            helper.assertValueEqual(count(a, Items.WHEAT_SEEDS), 0, "the giver kept them");
            helper.assertValueEqual(progress(helper, a, "deliver_q", 0), 5L, "5 of 8");
            helper.assertValueEqual(API.deliverPreview(a, GIVER).get(0).tasks().get(0).progress(), 5L, "preview shows what was delivered");
            helper.assertTrue(!API.deliver(a, GIVER).changed(), "nothing to give: nothing changes");

            give(a, Items.WHEAT_SEEDS, 6);
            DeliverResult second = API.deliver(a, GIVER);
            helper.assertValueEqual(second.completed().stream().map(Quest::id).toList(), List.of(R + "deliver_q"), "completed");
            helper.assertValueEqual(count(a, Items.WHEAT_SEEDS), 3, "only what was missing was taken");
            assertStatus(helper, a, "deliver_q", QuestStatus.COMPLETED);
            helper.assertValueEqual(count(a, Items.COPPER_INGOT), 3, "reward given on delivery");
            helper.assertTrue(API.deliver(a, "someone_else").quests().isEmpty(), "another giver has nothing");
        }
        helper.succeed();
    }

    /** The Deliver chooser: delivering to one quest touches that quest only. */
    @GameTest(template = "empty")
    public static void deliverToOneQuestOnly(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            accept(helper, a, "deliver_q");
            accept(helper, a, "deliver_look");
            give(a, Items.WHEAT_SEEDS, 8);
            give(a, Items.CARROT, 2);
            helper.assertValueEqual(API.deliverPreview(a, GIVER).size(), 2, "two delivery quests of the giver");
            var one = API.deliverPreview(a, GIVER, R + "deliver_look");
            helper.assertTrue(one.isPresent() && one.get().quest().id().equals(R + "deliver_look") && one.get().tasks().get(0).have() == 2,
                    "preview of one quest");
            helper.assertTrue(API.deliverPreview(a, GIVER, R + "no_such_quest").isEmpty(), "unknown quest: no preview");
            helper.assertTrue(API.deliverPreview(a, "someone_else", R + "deliver_look").isEmpty(), "another giver's quest: no preview");

            DeliverResult result = API.deliver(a, GIVER, R + "deliver_look");
            helper.assertValueEqual(result.quests().size(), 1, "one quest in the result");
            helper.assertValueEqual(result.completed().stream().map(Quest::id).toList(), List.of(R + "deliver_look"), "that one completed");
            assertStatus(helper, a, "deliver_look", QuestStatus.COMPLETED);
            helper.assertValueEqual(count(a, Items.WHEAT_SEEDS), 8, "the other quest's seeds were not touched");
            helper.assertValueEqual(progress(helper, a, "deliver_q", 0), 0L, "the other quest got nothing");
            assertStatus(helper, a, "deliver_q", QuestStatus.ACTIVE);

            helper.assertTrue(API.deliver(a, GIVER, R + "deliver_look").quests().isEmpty(), "not active any more: nothing");
            helper.assertTrue(API.deliver(a, "someone_else", R + "deliver_q").quests().isEmpty(), "a quest of another giver cannot be delivered here");
            helper.assertValueEqual(count(a, Items.WHEAT_SEEDS), 8, "still there");
            helper.assertTrue(API.deliver(a, GIVER, R + "deliver_q").completed().size() == 1, "now the other one");
            helper.assertValueEqual(count(a, Items.WHEAT_SEEDS), 0, "seeds taken");
        }
        helper.succeed();
    }

    /** consume: false — the giver only looks: nothing is taken, and the best look counts. */
    @GameTest(template = "empty")
    public static void deliverWithoutConsuming(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            accept(helper, a, "deliver_look");
            give(a, Items.CARROT, 1);
            DeliverResult first = API.deliver(a, GIVER);
            helper.assertTrue(first.completed().isEmpty(), "not enough yet");
            helper.assertValueEqual(count(a, Items.CARROT), 1, "not taken");
            helper.assertValueEqual(progress(helper, a, "deliver_look", 0), 1L, "seen");
            give(a, Items.CARROT, 1);
            helper.assertValueEqual(API.deliver(a, GIVER).completed().size(), 1, "completed");
            helper.assertValueEqual(count(a, Items.CARROT), 2, "still all there");
            assertStatus(helper, a, "deliver_look", QuestStatus.COMPLETED);
        }
        helper.succeed();
    }

    /** A delivery quest with another task is completed by the next delivery after the last task, even with nothing to give. */
    @GameTest(template = "empty")
    public static void deliverAfterTheOtherTasks(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            accept(helper, a, "deliver_task");
            give(a, Items.BREAD, 4);
            helper.assertTrue(API.deliver(a, GIVER).completed().isEmpty(), "the other task is not done");
            helper.assertValueEqual(count(a, Items.BREAD), 0, "bread delivered");
            fire(a, "inspected");
            assertStatus(helper, a, "deliver_task", QuestStatus.ACTIVE); // done, but it is the giver who closes it
            helper.assertTrue(QuestStates.areTasksDone(server(helper), a.getUUID(), quest("deliver_task")), "all tasks done");
            DeliverResult closing = API.deliver(a, GIVER);
            helper.assertValueEqual(closing.completed().size(), 1, "closed with nothing to hand over");
            helper.assertTrue(closing.quests().get(0).tasks().isEmpty(), "no installment");
            assertStatus(helper, a, "deliver_task", QuestStatus.COMPLETED);
        }
        helper.succeed();
    }

    /** sequence: the second item is not taken while the first is missing; any: stops at the first done. */
    @GameTest(template = "empty")
    public static void deliverModes(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            accept(helper, a, "deliver_seq");
            give(a, Items.STONE, 3);
            API.deliver(a, GIVER);
            helper.assertValueEqual(count(a, Items.STONE), 3, "stone waits for the sticks");
            give(a, Items.STICK, 2);
            give(a, Items.STONE, 2);
            DeliverResult both = API.deliver(a, GIVER);
            helper.assertValueEqual(both.completed().size(), 1, "both in one go");
            helper.assertValueEqual(count(a, Items.STONE), 2, "only three stones were taken");
            helper.assertValueEqual(count(a, Items.STICK), 0, "sticks taken");

            accept(helper, a, "deliver_any");
            give(a, Items.PUMPKIN, 1);
            give(a, Items.MELON, 1);
            API.deliver(a, GIVER);
            assertStatus(helper, a, "deliver_any", QuestStatus.COMPLETED);
            helper.assertValueEqual(count(a, Items.PUMPKIN) + count(a, Items.MELON), 1, "one is enough");
        }
        helper.succeed();
    }

    // --- trigger and start ---

    @GameTest(template = "empty")
    public static void triggerTaskIsThePlayersOwn(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        ServerPlayer b = player(helper, "b");
        {
            accept(helper, a, "trig_q");
            fire(a, "other");
            assertStatus(helper, a, "trig_q", QuestStatus.ACTIVE);
            fire(b, "ping"); // another player's event is not a's
            assertStatus(helper, a, "trig_q", QuestStatus.ACTIVE);
            fire(a, "ping");
            Delivery.deliver(a, "test_rt_npc", "test_runtime/trig_q");
            assertStatus(helper, a, "trig_q", QuestStatus.COMPLETED);
            fire(a, "ping"); // a second time does nothing
            helper.assertValueEqual(QuestStates.state(a, quest("trig_q")).completions(), 1, "completed once");
        }
        helper.succeed();
    }

    /** A start trigger gives the quest (active), once, with its chance and its requirements; the event itself does not count for it. */
    @GameTest(template = "empty")
    public static void startTriggers(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            fire(a, "found_zero");
            assertStatus(helper, a, "start_zero", QuestStatus.LOCKED);
            fire(a, "found_one");
            assertStatus(helper, a, "start_one", QuestStatus.ACTIVE);
            QuestStates.complete(a, R + "start_one");
            fire(a, "found_one");
            assertStatus(helper, a, "start_one", QuestStatus.COMPLETED); // only once

            fire(a, "found_req"); // requirement missing
            assertStatus(helper, a, "start_req", QuestStatus.LOCKED);
            QuestStates.complete(a, R + "qt_a");
            fire(a, "found_req");
            assertStatus(helper, a, "start_req", QuestStatus.ACTIVE);

            fire(a, "found_same");
            assertStatus(helper, a, "start_same", QuestStatus.ACTIVE); // the event that gave it is not its task
            fire(a, "found_same");
            assertStatus(helper, a, "start_same", QuestStatus.COMPLETED);
        }
        helper.succeed();
    }

    /**
     * A lead (a start quest whose quests task asks only that another quest be taken, "@active") closes by itself when
     * the player accepts that quest, and at once if it was already taken; another player's acceptance does not count.
     */
    @GameTest(template = "empty")
    public static void leadClosesWhenItsQuestIsTaken(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        ServerPlayer b = player(helper, "b");
        ResourceLocation world = ResourceLocation.parse("test_rt:lead_world");
        helper.assertFalse(API.onBoard(a, world), "a has not taken the quest that waits for the trigger");
        fire(a, "lead_found");
        assertStatus(helper, a, "lead", QuestStatus.ACTIVE);
        helper.assertValueEqual(progress(helper, a, "lead", 0), 0L, "nothing taken yet");
        accept(helper, b, "lead_target");
        assertStatus(helper, a, "lead", QuestStatus.ACTIVE);
        accept(helper, a, "lead_target");
        assertStatus(helper, a, "lead", QuestStatus.COMPLETED);
        helper.assertTrue(API.onBoard(a, world), "a took it");
        fire(a, "lead_found");
        assertStatus(helper, a, "lead", QuestStatus.COMPLETED);   // given once only
        // already taken when the lead starts: it closes at once
        fire(b, "lead_late");
        assertStatus(helper, b, "lead_late", QuestStatus.COMPLETED);
        helper.assertTrue(API.onBoard(b, ResourceLocation.parse("test_rt:nobody_waits")), "no quest waits: on board");
        helper.assertTrue(quest("lead").dependencies().isEmpty(), "a quest only taken is no dependency");
        helper.succeed();
    }

    // --- counter ---

    @GameTest(template = "empty")
    public static void counterTask(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            resetCounters("test_rt:pre", "test_rt:two");
            API.setCounter("test_rt:pre", 3);
            helper.assertValueEqual(API.counter("test_rt:pre"), 3L, "counter read back");
            accept(helper, a, "counter_pre");
            helper.assertValueEqual(progress(helper, a, "counter_pre", 0), 3L, "a counter set before counts at acceptance");
            API.setCounter("test_rt:pre", 4);
            helper.assertValueEqual(progress(helper, a, "counter_pre", 0), 4L, "follows the counter");
            API.setCounter("test_rt:pre", 1);
            helper.assertValueEqual(progress(helper, a, "counter_pre", 0), 1L, "and can go down");
            API.setCounter("test_rt:pre", 9);
            Delivery.deliver(a, "test_rt_npc", "test_runtime/counter_pre");
            assertStatus(helper, a, "counter_pre", QuestStatus.COMPLETED);
            helper.assertValueEqual(progress(helper, a, "counter_pre", 0), 5L, "clamped to the target");

            // two tasks on one counter
            accept(helper, a, "counter_two");
            API.setCounter("test_rt:two", 2);
            helper.assertTrue(QuestStates.isTaskDone(server(helper), a.getUUID(), quest("counter_two"), 1)
                    && !QuestStates.isTaskDone(server(helper), a.getUUID(), quest("counter_two"), 0), "second task done, first not");
            API.setCounter("test_rt:two", 4);
            Delivery.deliver(a, "test_rt_npc", "test_runtime/counter_two");
            assertStatus(helper, a, "counter_two", QuestStatus.COMPLETED);
        }
        helper.succeed();
    }

    /** A counter that finishes a quest while its player is offline: completed, the rewards wait for their login. */
    @GameTest(template = "empty")
    public static void counterCompletesWhileOffline(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a"); // a fake player is never in the player list: offline for the engine
        ServerPlayer b = player(helper, "b");
        {
            MinecraftServer server = server(helper);
            resetCounters("test_rt:off");
            helper.assertValueEqual(QuestStates.give(a, R + "counter_off"), GiveResult.OK, "give automatic quest");
            API.setCounter("test_rt:off", 5);
            assertStatus(helper, a, "counter_off", QuestStatus.COMPLETED);
            helper.assertValueEqual(QuestStates.unclaimed(server, a.getUUID()), List.of(R + "counter_off"), "waiting for a");
            helper.assertValueEqual(count(a, Items.GOLD_INGOT), 0, "a was not there to get it");
            QuestRuntime.onLogin(b);
            helper.assertValueEqual(count(b, Items.GOLD_INGOT), 0, "another player gets nothing");
            QuestRuntime.onLogin(a);
            helper.assertValueEqual(count(a, Items.GOLD_INGOT), 1, "a got the reward");
            helper.assertTrue(QuestStates.unclaimed(server, a.getUUID()).isEmpty(), "claimed");
            QuestRuntime.onLogin(a);
            helper.assertValueEqual(count(a, Items.GOLD_INGOT), 1, "and not twice");
        }
        helper.succeed();
    }

    // --- quests task ---

    @GameTest(template = "empty")
    public static void questsTask(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        ServerPlayer b = player(helper, "b");
        {
            accept(helper, a, "quests_q");
            accept(helper, a, "qt_a");
            accept(helper, a, "qt_b");
            helper.assertValueEqual(progress(helper, a, "quests_q", 0), 0L, "none yet");
            fire(a, "qt_a");
            API.deliver(a, GIVER, R + "qt_a");
            helper.assertValueEqual(progress(helper, a, "quests_q", 0), 1L, "one of two");
            fire(a, "qt_b");
            API.deliver(a, GIVER, R + "qt_b");
            Delivery.deliver(a, "test_rt_npc", "test_runtime/quests_q");
            assertStatus(helper, a, "quests_q", QuestStatus.COMPLETED);

            // already done when it is accepted
            accept(helper, a, "qt_c");
            fire(a, "qt_c");
            API.deliver(a, GIVER, R + "qt_c");
            accept(helper, a, "quests_pre");
            Delivery.deliver(a, "test_rt_npc", "test_runtime/quests_pre");
            assertStatus(helper, a, "quests_pre", QuestStatus.COMPLETED);

            // another player's completions do not count
            accept(helper, a, "quests_p");
            accept(helper, b, "qt_p");
            fire(b, "qt_p");
            API.deliver(b, GIVER, R + "qt_p");
            assertStatus(helper, a, "quests_p", QuestStatus.ACTIVE);
            accept(helper, a, "qt_p");
            fire(a, "qt_p");
            API.deliver(a, GIVER, R + "qt_p");
            Delivery.deliver(a, "test_rt_npc", "test_runtime/quests_p");
            assertStatus(helper, a, "quests_p", QuestStatus.COMPLETED);
        }
        helper.succeed();
    }

    // --- modes through events ---

    @GameTest(template = "empty")
    public static void taskModes(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            accept(helper, a, "seq_q");
            fire(a, "s2"); // not the current task
            helper.assertValueEqual(progress(helper, a, "seq_q", 1), 0L, "out of order does not count");
            fire(a, "s1");
            fire(a, "s3");
            assertStatus(helper, a, "seq_q", QuestStatus.ACTIVE);
            fire(a, "s2");
            fire(a, "s3");
            Delivery.deliver(a, "test_rt_npc", "test_runtime/seq_q");
            assertStatus(helper, a, "seq_q", QuestStatus.COMPLETED);

            accept(helper, a, "any_q");
            fire(a, "a2");
            Delivery.deliver(a, "test_rt_npc", "test_runtime/any_q");
            assertStatus(helper, a, "any_q", QuestStatus.COMPLETED);

            accept(helper, a, "all_q");
            fire(a, "l2");
            assertStatus(helper, a, "all_q", QuestStatus.ACTIVE);
            fire(a, "l1");
            Delivery.deliver(a, "test_rt_npc", "test_runtime/all_q");
            assertStatus(helper, a, "all_q", QuestStatus.COMPLETED);
        }
        helper.succeed();
    }

    // --- rewards ---

    /** Every reward type, given to the one who completed the quest and to nobody else. */
    @GameTest(template = "empty")
    public static void allRewardTypes(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        ServerPlayer b = player(helper, "b");
        AtomicInteger hook = new AtomicInteger();
        List<String> hooked = new ArrayList<>();
        API.onRewardTrigger(ResourceLocation.parse("test_rt:reward_hook"), (p, q) -> {
            hook.incrementAndGet();
            hooked.add(p.getGameProfile().getName() + "@" + q.id());
        });
        {
            MinecraftServer server = server(helper);
            var board = server.getScoreboard();
            Objective trig = board.getObjective("fq_trig");
            if (trig == null)
                trig = board.addObjective("fq_trig", ObjectiveCriteria.TRIGGER, Component.literal("t"),
                        ObjectiveCriteria.RenderType.INTEGER, true, null);
            ScoreAccess score = board.getOrCreatePlayerScore(a, trig);
            score.set(0);
            score.unlock();

            accept(helper, a, "rewards_q");
            helper.assertValueEqual(hook.get(), 0, "nothing before");
            fire(a, "go_rewards");
            Delivery.deliver(a, "test_rt_npc", "test_runtime/rewards_q");
            assertStatus(helper, a, "rewards_q", QuestStatus.COMPLETED);

            helper.assertValueEqual(count(a, Items.DIAMOND), 3, "item");
            int paper = 0;
            for (ItemStack s : a.getInventory().items)
                if (s.is(Items.PAPER)) {
                    helper.assertTrue(s.get(DataComponents.CUSTOM_MODEL_DATA) != null
                            && s.get(DataComponents.CUSTOM_MODEL_DATA).equals(new CustomModelData(7)), "components kept");
                    paper += s.getCount();
                }
            helper.assertValueEqual(paper, 100, "a stack above 64 is split");
            helper.assertValueEqual(a.experienceLevel, 3, "7 points make level 1, then 2 levels");
            helper.assertValueEqual(count(a, Items.EMERALD), 2, "loot table");
            helper.assertTrue(a.getTags().contains("fq_server_tag"), "command as the server runs on the player");
            helper.assertTrue(!a.getTags().contains("fq_player_tag"), "command as the player has the player's permission");
            helper.assertValueEqual(score.get(), 1, "a command as the player that needs no permission works");
            helper.assertTrue(QuestStates.isUnlocked(a, ResourceLocation.parse("minecraft:netherite_ingot")), "unlock: an item");
            helper.assertTrue(QuestStates.isUnlocked(a, ResourceLocation.parse("minecraft:oak_planks")), "unlock: a tag");
            helper.assertTrue(!QuestStates.isUnlocked(b, ResourceLocation.parse("minecraft:oak_planks")), "not for another player");
            helper.assertTrue(API.isUnlocked(a, Items.BIRCH_PLANKS) && !API.isUnlocked(a, Items.DIRT), "unlocked through the API");
            helper.assertValueEqual(hook.get(), 1, "the trigger reward called its handler once");
            helper.assertValueEqual(hooked, List.of("rt-a@" + R + "rewards_q"), "with the completer and the quest");

            // another player got nothing
            helper.assertValueEqual(count(b, Items.DIAMOND) + count(b, Items.EMERALD), 0, "b got no items");
            helper.assertTrue(b.getTags().isEmpty() && b.experienceLevel == 0, "b got no commands or xp");
            helper.assertTrue(QuestStates.unclaimed(server, a.getUUID()).isEmpty(), "claimed");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rewardGoesToTheCompleterOnly(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        ServerPlayer b = player(helper, "b");
        {
            accept(helper, a, "rewards_team");
            fire(a, "go_team");
            API.deliver(a, GIVER, R + "rewards_team");
            helper.assertValueEqual(count(a, Items.EMERALD), 5, "the completer");
            helper.assertValueEqual(count(b, Items.EMERALD), 0, "not the teammate");
        }
        helper.succeed();
    }

    /** What does not fit in the inventory is dropped at the player's feet. */
    @GameTest(template = "empty")
    public static void rewardDropsWhenFull(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            for (int i = 0; i < a.getInventory().items.size(); i++)
                a.getInventory().items.set(i, new ItemStack(Items.STONE, 64));
            accept(helper, a, "rewards_full");
            fire(a, "go_full");
            API.deliver(a, GIVER, R + "rewards_full");
            helper.assertValueEqual(count(a, Items.DIAMOND), 0, "no room");
            int dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, a.getBoundingBox().inflate(4),
                    e -> e.getItem().is(Items.DIAMOND)).stream().mapToInt(e -> e.getItem().getCount()).sum();
            helper.assertValueEqual(dropped, 70, "all dropped near the player");
        }
        helper.succeed();
    }

    // --- the facade ---

    @GameTest(template = "empty")
    public static void apiFacade(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            // the giver has many new side quests open: one is in front, talk_q waits behind; a
            // together quest another test's player took is in front all the same, so it is not counted
            QuestProgress prog = QuestProgress.get(server(helper));
            helper.assertValueEqual(API.offered(a, GIVER).stream().filter(q -> !q.main() && !q.isRepeatable() && !(q.together()
                    && prog.ownerIds().stream().anyMatch(o -> !o.equals(a.getUUID()) && prog.state(o, q.id()) != null))).count(), 1L,
                    "one new side quest offered");
            helper.assertTrue(!API.offeredNow(a, Quests.book().quest(R + "talk_q")), "talk_q is not in front");
            helper.assertTrue(API.waiting(a, GIVER).stream().anyMatch(q -> q.id().equals(R + "talk_q")), "talk_q waits behind");
            helper.assertValueEqual(API.status(a, R + "talk_q"), QuestStatus.OFFERED, "status");
            helper.assertValueEqual(API.status(a, "nope"), QuestStatus.LOCKED, "unknown quest");
            helper.assertTrue(!API.isCompleted(a, R + "talk_q") && !API.isCompleted(a, "nope"), "not completed");
            helper.assertValueEqual(API.accept(a, R + "talk_q"), AcceptResult.OK, "accept");
            helper.assertTrue(API.active(a, GIVER).stream().anyMatch(q -> q.id().equals(R + "talk_q")), "active");
            helper.assertValueEqual(API.abandon(a, R + "talk_q"), AbandonResult.OK, "abandon");
            API.accept(a, R + "talk_q");
            API.talked(a, "test_rt_target");
            API.deliver(a, GIVER, R + "talk_q");
            helper.assertTrue(API.isCompleted(a, R + "talk_q"), "completed");

            API.registerGiver(new GiverInfo() {
                @Override
                public String id() {
                    return "test_rt_api_giver";
                }

                @Override
                public Component displayName() {
                    return Component.literal("Api Giver");
                }
            });
            helper.assertTrue(API.giver("test_rt_api_giver").isPresent() && API.givers().size() >= 1, "giver registered");
            helper.assertTrue(Givers.knownPredicate() != null && Givers.knownPredicate().test("test_rt_api_giver")
                    && !Givers.knownPredicate().test("nobody"), "the validator's predicate knows the givers");
            helper.assertTrue(API.tasks().get(ResourceLocation.fromNamespaceAndPath(FrontierQuests.MODID, "trigger")) != null
                    && API.rewards().all().size() == 7 && API.conditions().all().size() >= 1, "registries");
        }
        helper.succeed();
    }

    /** Every task of this runtime has a type in the registry and is found by the right index key. */
    @GameTest(template = "empty")
    public static void indexKeysAreTaskTypes(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            accept(helper, a, "item_q");
            resetCounters("test_rt:idx");
            accept(helper, a, "counter_idx");
            accept(helper, a, "talk_q");
            ActiveTasks idx = QuestRuntime.index(server(helper));
            helper.assertValueEqual(idx.entries(ItemTask.TYPE, a.getUUID()).size(), 1, "item");
            helper.assertValueEqual(idx.entries(CounterTask.TYPE, a.getUUID()).size(), 2, "counters");
            helper.assertValueEqual(idx.entries(TalkTask.TYPE, a.getUUID()).size(), 1, "talk");
            helper.assertTrue(idx.entries(LocationTask.TYPE, a.getUUID()).isEmpty(), "no location");
            QuestStates.abandon(a, R + "item_q");
            QuestStates.abandon(a, R + "counter_idx");
            QuestStates.abandon(a, R + "talk_q");
        }
        helper.succeed();
    }
}
