package dev.carb.frontierquests.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.AbandonResult;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.quest.QuestLoader;
import dev.carb.frontierquests.quest.QuestValidator;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.runtime.ActiveTasks;
import dev.carb.frontierquests.runtime.Delivery;
import dev.carb.frontierquests.runtime.QuestRuntime;
import dev.carb.frontierquests.api.task.CounterTask;
import dev.carb.frontierquests.api.task.DeliverTask;
import dev.carb.frontierquests.api.task.ItemTask;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import dev.carb.frontierquests.api.quest.DeliverResult;
import dev.carb.frontierquests.api.quest.GiveResult;
import dev.carb.frontierquests.api.quest.QuestPreview;

/**
 * The three engine additions of F2: {@code on_accept} rewards, {@code consume} per delivery task and per-player
 * counters. Quests are in test_engine.json. The test world is kept between runs, so player counters live under
 * fresh random player ids and the one global counter is reset first.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class EngineAdditionsGameTests {
    private static final String E = "test_engine/";
    private static final String GIVER = "test_en_npc";
    private static final FrontierQuestsApi API = FrontierQuestsApi.get();
    private static final ResourceLocation TC = ResourceLocation.parse("test_en:tc");

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "en-" + name));
        p.setPos(helper.absoluteVec(new Vec3(1, 2, 1)));
        return p;
    }

    private static MinecraftServer server(GameTestHelper helper) {
        return helper.getLevel().getServer();
    }


    private static Quest quest(String id) {
        Quest quest = Quests.book().quest(E + id);
        if (quest == null)
            throw new GameTestAssertException("quest " + id + " did not load");
        return quest;
    }

    private static void accept(GameTestHelper helper, ServerPlayer p, String id) {
        helper.assertValueEqual(QuestStates.accept(p, E + id), AcceptResult.OK, "accept " + id);
    }

    private static void assertStatus(GameTestHelper helper, ServerPlayer p, String id, QuestStatus expected) {
        helper.assertValueEqual(QuestStates.status(p, E + id), expected, id + " for " + p.getGameProfile().getName());
    }

    private static long progress(GameTestHelper helper, ServerPlayer p, String id, int task) {
        Quest q = quest(id);
        return QuestStates.progress(server(helper), p.getUUID(), q, task);
    }

    private static void give(ServerPlayer p, Item item, int n) {
        p.getInventory().add(new ItemStack(item, n));
    }

    private static int count(ServerPlayer p, Item item) {
        return p.getInventory().countItem(item);
    }

    private static DynamicOps<JsonElement> ops(GameTestHelper helper) {
        return RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess());
    }

    // --- on_accept ---

    /** The accepting player gets the items right away; another player gets them when accepting their own. */
    @GameTest(template = "empty")
    public static void onAcceptGivesToTheAcceptor(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        ServerPlayer b = player(helper, "b");
        {
            helper.assertTrue(quest("accept_gift").onAccept().size() == 1, "on_accept parsed");
            helper.assertValueEqual(count(a, Items.DIAMOND), 0, "nothing before accepting");
            accept(helper, a, "accept_gift");
            helper.assertValueEqual(count(a, Items.DIAMOND), 2, "a got the letter");
            helper.assertValueEqual(count(b, Items.DIAMOND), 0, "b did not");
            helper.assertValueEqual(QuestStates.accept(a, E + "accept_gift"), AcceptResult.ALREADY_ACTIVE, "already active");
            helper.assertValueEqual(count(a, Items.DIAMOND), 2, "and no second gift");
            accept(helper, b, "accept_gift");
            helper.assertValueEqual(count(b, Items.DIAMOND), 2, "b got her own");
        }
        helper.succeed();
    }

    /** A quest given (give, also forced) hands its on_accept items to the player it is given to. */
    @GameTest(template = "empty")
    public static void onAcceptWhenGiven(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            helper.assertValueEqual(QuestStates.give(a, E + "give_gift"), GiveResult.OK, "give");
            helper.assertValueEqual(count(a, Items.EMERALD), 3, "gift on give");
            helper.assertValueEqual(QuestStates.give(a, E + "give_gift"), GiveResult.ALREADY_ACTIVE, "second give refused");
            helper.assertValueEqual(count(a, Items.EMERALD), 3, "no gift when refused");
            QuestStates.give(a, E + "give_gift", true);
            helper.assertValueEqual(count(a, Items.EMERALD), 6, "a forced restart is a new start");
        }
        helper.succeed();
    }

    /** Every repeat of a quest hands the items over again. */
    @GameTest(template = "empty")
    public static void onAcceptOnEveryRepeat(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            for (int round = 1; round <= 3; round++) {
                accept(helper, a, "repeat_gift");
                helper.assertValueEqual(count(a, Items.GOLD_INGOT), round, "gift of round " + round);
                API.trigger(a, "test_en:repeat_go");
                API.deliver(a, "test_en_npc", "test_engine/repeat_gift");
                assertStatus(helper, a, "repeat_gift", round < 3 ? QuestStatus.OFFERED : QuestStatus.COMPLETED);
            }
        }
        helper.succeed();
    }

    /**
     * Dropped and taken again: the on_accept items do not come twice, neither for a plain quest nor in
     * the same run of a repeatable one; an admin reset forgets them, and the next run of a repeat gives them again.
     */
    @GameTest(template = "empty")
    public static void onAcceptOncePerRun(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            accept(helper, a, "accept_gift");
            helper.assertValueEqual(QuestStates.abandon(a, E + "accept_gift"), AbandonResult.OK, "abandoned");
            accept(helper, a, "accept_gift");
            helper.assertValueEqual(count(a, Items.DIAMOND), 2, "taken again: no second gift");
            helper.assertTrue(QuestStates.reset(server(helper), a.getUUID(), E + "accept_gift"), "admin reset");
            accept(helper, a, "accept_gift");
            helper.assertValueEqual(count(a, Items.DIAMOND), 4, "after a reset it comes again");

            accept(helper, a, "repeat_gift");
            API.trigger(a, "test_en:repeat_go");
            API.deliver(a, "test_en_npc", "test_engine/repeat_gift");
            accept(helper, a, "repeat_gift");
            helper.assertValueEqual(count(a, Items.GOLD_INGOT), 2, "second run: its gift");
            helper.assertValueEqual(QuestStates.abandon(a, E + "repeat_gift"), AbandonResult.OK, "repeat abandoned");
            accept(helper, a, "repeat_gift");
            helper.assertValueEqual(count(a, Items.GOLD_INGOT), 2, "same run taken again: no gift");
        }
        helper.succeed();
    }

    /** The items are handed over before the state tasks are computed, so a gift can be what the task asks for. */
    @GameTest(template = "empty")
    public static void onAcceptComesBeforeTheFirstCheck(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            accept(helper, a, "gift_counts");
            helper.assertValueEqual(progress(helper, a, "gift_counts", 0), 3L, "counted at acceptance");
            Delivery.deliver(a, "test_en_npc", "test_engine/gift_counts");
            assertStatus(helper, a, "gift_counts", QuestStatus.COMPLETED);
        }
        helper.succeed();
    }

    /** on_accept is a known field (no typo warning) and its rewards are validated like the others. */
    @GameTest(template = "empty")
    public static void onAcceptIsValidated(GameTestHelper helper) {
        List<ValidationIssue> issues = new ArrayList<>();
        JsonElement json = JsonParser.parseString("""
                { "title": "T", "giver": "g", "quests": [
                  { "id": "x/one", "title": "One", "tasks": [ { "type": "checkmark" } ],
                    "on_accept": [ { "type": "item", "item": "minecraft:no_such_item_at_all" } ] },
                  { "id": "x/two", "title": "Two", "tasks": [ { "type": "checkmark" } ],
                    "on_accept": [ { "type": "xp", "amount": 3 } ] } ] }
                """);
        QuestLine line = QuestLoader.parseLine(ResourceLocation.parse("test:x"), json, ops(helper), issues).orElseThrow();
        helper.assertTrue(issues.isEmpty(), "no unknown-field warning: " + issues);
        helper.assertValueEqual(line.quests().get(1).onAccept().size(), 1, "parsed");
        var report = QuestValidator.validate(List.of(line), issues, null);
        helper.assertTrue(report.has("x/one", "on_accept 0") && report.has("x/one", "no_such_item_at_all"), "bad item reported: " + report.issues());
        helper.assertTrue(report.issues().stream().noneMatch(i -> i.where().equals("x/two")), "good one is clean");
        helper.succeed();
    }

    // --- consume per task ---

    /** One task is only shown, the next one is taken, in the same quest; the preview says which. */
    @GameTest(template = "empty")
    public static void consumePerDeliverTask(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            helper.assertTrue(quest("consume_mix").tasks().get(0).def() instanceof DeliverTask d && d.consume().equals(Optional.of(false))
                    && quest("consume_mix").tasks().get(1).def() instanceof DeliverTask e && e.consume().isEmpty(), "consume parsed");
            accept(helper, a, "consume_mix");
            give(a, Items.WHEAT_SEEDS, 2);
            give(a, Items.BREAD, 1);

            List<QuestPreview> preview = API.deliverPreview(a, GIVER).stream().filter(p -> p.quest().id().equals(E + "consume_mix")).toList();
            helper.assertValueEqual(preview.size(), 1, "one preview");
            QuestPreview p = preview.get(0);
            helper.assertTrue(!p.tasks().get(0).consume() && p.tasks().get(1).consume() && p.consume(), "flags: shown, taken; the quest takes something");
            helper.assertValueEqual(p.tasks().get(0).have(), 2L, "has the seeds");

            DeliverResult first = API.deliver(a, GIVER);
            helper.assertTrue(first.completed().isEmpty(), "one bread short");
            helper.assertValueEqual(count(a, Items.WHEAT_SEEDS), 2, "seeds only looked at");
            helper.assertValueEqual(count(a, Items.BREAD), 0, "bread taken");
            helper.assertValueEqual(progress(helper, a, "consume_mix", 0), 2L, "seeds seen");
            helper.assertValueEqual(progress(helper, a, "consume_mix", 1), 1L, "one bread given");
            give(a, Items.BREAD, 1);
            helper.assertValueEqual(API.deliver(a, GIVER).completed().size(), 1, "completed");
            helper.assertValueEqual(count(a, Items.WHEAT_SEEDS), 2, "seeds still there");
            assertStatus(helper, a, "consume_mix", QuestStatus.COMPLETED);
        }
        helper.succeed();
    }

    /**
     * {@code made_by_self}: only what the player made by hand counts, up to the credit; a kept dish uses the
     * credit up, a dish only looked at leaves it.
     */
    @GameTest(template = "empty")
    public static void madeBySelfTakesOnlyHandMadeItems(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            accept(helper, a, "made_by_self");
            give(a, Items.BAKED_POTATO, 1);
            give(a, Items.BREAD, 2);
            API.deliver(a, GIVER);
            helper.assertValueEqual(progress(helper, a, "made_by_self", 0), 0L, "a potato from somebody else is not shown");
            helper.assertValueEqual(count(a, Items.BREAD), 2, "bought bread stays in the pocket");
            API.madeByHand(a, new net.minecraft.world.item.ItemStack(Items.BAKED_POTATO));
            API.madeByHand(a, new net.minecraft.world.item.ItemStack(Items.BREAD));
            API.madeByHand(a, new net.minecraft.world.item.ItemStack(Items.STICK, 5));
            helper.assertValueEqual(API.madeByHand(a, Items.STICK), 0L, "items no made_by_self task asks for are not kept");
            API.deliver(a, GIVER);
            helper.assertValueEqual(progress(helper, a, "made_by_self", 0), 1L, "the hand-baked potato is shown");
            helper.assertValueEqual(progress(helper, a, "made_by_self", 1), 1L, "only the hand-made loaf is taken");
            helper.assertValueEqual(count(a, Items.BREAD), 1, "the other loaf stays");
            helper.assertValueEqual(API.madeByHand(a, Items.BREAD), 0L, "the loaf given uses its credit");
            helper.assertValueEqual(API.madeByHand(a, Items.BAKED_POTATO), 1L, "showing keeps the credit");
            API.madeByHand(a, new net.minecraft.world.item.ItemStack(Items.BREAD));
            helper.assertValueEqual(API.deliver(a, GIVER).completed().size(), 1, "completed with a second hand-made loaf");
        }
        helper.succeed();
    }

    /** An item task of a delivery quest can take against the quest's "look only", and the other still looks. */
    @GameTest(template = "empty")
    public static void consumeOverridesTheQuest(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            accept(helper, a, "consume_override");
            give(a, Items.CARROT, 2);
            give(a, Items.APPLE, 2);
            QuestPreview p = API.deliverPreview(a, GIVER).stream().filter(q -> q.quest().id().equals(E + "consume_override")).findFirst().orElseThrow();
            helper.assertTrue(p.tasks().get(0).consume() && !p.tasks().get(1).consume(), "flags: carrots taken, apples shown");
            helper.assertValueEqual(API.deliver(a, GIVER).completed().size(), 1, "completed");
            helper.assertValueEqual(count(a, Items.CARROT), 0, "carrots taken");
            helper.assertValueEqual(count(a, Items.APPLE), 2, "apples kept");
        }
        helper.succeed();
    }

    /** consume on an item task of a quest that is not a delivery does nothing: the validator says so. */
    @GameTest(template = "empty")
    public static void consumeOnAPlainItemTaskIsWarned(GameTestHelper helper) {
        var report = Quests.book().report();
        helper.assertTrue(report.has(E + "consume_plain", "consume"), "warned: " + report.issues());
        helper.assertTrue(quest("consume_plain").tasks().get(0).def() instanceof ItemTask t && t.consume().equals(Optional.of(true)), "still parsed");
        helper.succeed();
    }

    /** Carried items that a later task used or took are not asked for again. */
    @GameTest(template = "empty")
    public static void usedUpItemsAreNotAskedAgain(GameTestHelper helper) {
        ServerPlayer a = player(helper, "used");
        List<ServerPlayer> players = List.of(a);
        accept(helper, a, "used_up");
        give(a, Items.STICK, 4);
        QuestRuntime.tick(a.server, players, 10);
        helper.assertValueEqual(progress(helper, a, "used_up", 0), 4L, "sticks carried");
        a.getInventory().clearContent();
        QuestRuntime.markDirty(a);
        QuestRuntime.tick(a.server, players, 20);
        helper.assertValueEqual(progress(helper, a, "used_up", 0), 0L, "put away before any use: asked again");
        give(a, Items.STICK, 3);
        API.trigger(a, ResourceLocation.parse("test_en:nailed"));
        helper.assertValueEqual(progress(helper, a, "used_up", 0), 4L, "used: done with fewer left");
        a.getInventory().clearContent();
        QuestRuntime.markDirty(a);
        QuestRuntime.tick(a.server, players, 30);
        API.trigger(a, ResourceLocation.parse("test_en:pried"));
        API.deliver(a, GIVER);
        assertStatus(helper, a, "used_up", QuestStatus.COMPLETED);

        accept(helper, a, "used_up_sequence");
        give(a, Items.BONE, 1);
        QuestRuntime.markDirty(a);
        QuestRuntime.tick(a.server, players, 40);
        API.deliver(a, GIVER);
        helper.assertValueEqual(count(a, Items.BONE), 0, "bone handed over");
        QuestRuntime.tick(a.server, players, 50);
        API.trigger(a, ResourceLocation.parse("test_en:struck"));
        API.deliver(a, GIVER);
        assertStatus(helper, a, "used_up_sequence", QuestStatus.COMPLETED);

        accept(helper, a, "handed_over_last");
        give(a, Items.FLINT, 1);
        QuestRuntime.markDirty(a);
        QuestRuntime.tick(a.server, players, 60);
        API.deliver(a, GIVER);
        assertStatus(helper, a, "handed_over_last", QuestStatus.COMPLETED);
        helper.succeed();
    }

    // --- player counters ---

    private static ActiveTasks.Entry entryOf(ActiveTasks idx, String questId) {
        return idx.counterEntries(TC).stream().filter(e -> e.quest().id().equals(E + questId)).findFirst().orElse(null);
    }

    /** scope is read ("global" by default); a bad scope loses only that quest. */
    @GameTest(template = "empty")
    public static void counterScopeParses(GameTestHelper helper) {
        helper.assertTrue(quest("tc_q").tasks().get(0).def() instanceof CounterTask t && t.scope() == CounterTask.Scope.PLAYER, "player");
        helper.assertTrue(quest("tc_global").tasks().get(0).def() instanceof CounterTask t && t.scope() == CounterTask.Scope.GLOBAL, "default global");
        List<ValidationIssue> issues = new ArrayList<>();
        JsonElement json = JsonParser.parseString("""
                { "title": "T", "giver": "g", "quests": [
                  { "id": "x/bad", "title": "Bad", "tasks": [ { "type": "counter", "id": "a:b", "count": 1, "scope": "team" } ] },
                  { "id": "x/ok", "title": "Ok", "tasks": [ { "type": "counter", "id": "a:b", "count": 1, "scope": "player" } ] } ] }
                """);
        QuestLine line = QuestLoader.parseLine(ResourceLocation.parse("test:x"), json, ops(helper), issues).orElseThrow();
        helper.assertValueEqual(line.quests().stream().map(Quest::id).toList(), List.of("x/ok"), "only the bad one is skipped");
        helper.succeed();
    }

    /** What happened before accepting counts; later changes move the progress; the global counter of the same id is a different number. */
    @GameTest(template = "empty")
    public static void playerCounterCountsBeforeAcceptance(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            MinecraftServer server = server(helper);
            API.setCounter(TC, 0);
            API.setPlayerCounter(server, a.getUUID(), TC, 2);
            helper.assertValueEqual(API.playerCounter(a, TC), 2L, "read by player");
            helper.assertValueEqual(API.playerCounter(a.getUUID(), TC), 2L, "read by id");
            helper.assertValueEqual(API.counter(TC), 0L, "the global counter is another number");
            accept(helper, a, "tc_q");
            helper.assertValueEqual(progress(helper, a, "tc_q", 0), 2L, "counted at acceptance");
            API.setPlayerCounter(server, a.getUUID(), TC, 1);
            helper.assertValueEqual(progress(helper, a, "tc_q", 0), 1L, "and can go down");
            API.addPlayerCounter(a, TC, 1);
            helper.assertValueEqual(progress(helper, a, "tc_q", 0), 2L, "add moves it");
            helper.assertValueEqual(count(a, Items.EMERALD), 0, "not done yet");
            API.addPlayerCounter(a, TC, 5);
            Delivery.deliver(a, "test_en_npc", "test_engine/tc_q");
            assertStatus(helper, a, "tc_q", QuestStatus.COMPLETED);
            helper.assertValueEqual(count(a, Items.EMERALD), 1, "the player got the reward");
            helper.assertValueEqual(API.playerCounter(a, TC), 7L, "counter keeps counting");
            API.addPlayerCounter(a, TC, -100);
            helper.assertValueEqual(API.playerCounter(a, TC), 0L, "never below zero");

            // a global counter task with the same id is not moved by player counters, and the other way round
            accept(helper, a, "tc_global");
            API.addPlayerCounter(a, TC, 5);
            helper.assertValueEqual(progress(helper, a, "tc_global", 0), 0L, "player counter does not move a global task");
            API.setCounter(TC, 1);
            helper.assertValueEqual(progress(helper, a, "tc_global", 0), 1L, "global counter moves it");
            helper.assertValueEqual(API.playerCounter(a, TC), 5L, "and leaves the player counter alone");
            QuestStates.abandon(a, E + "tc_global");
            API.setCounter(TC, 0);
        }
        helper.succeed();
    }

    /** Two players count apart. */
    @GameTest(template = "empty")
    public static void playerCountersAreIndependent(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        ServerPlayer b = player(helper, "b");
        {
            MinecraftServer server = server(helper);
            accept(helper, a, "tc_big");
            accept(helper, b, "tc_big");
            API.addPlayerCounter(a, TC, 4);
            helper.assertValueEqual(progress(helper, a, "tc_big", 0), 4L, "a moved");
            helper.assertValueEqual(progress(helper, b, "tc_big", 0), 0L, "b did not");
            API.setPlayerCounter(server, b.getUUID(), TC, 6);
            helper.assertValueEqual(progress(helper, b, "tc_big", 0), 6L, "b moved by id");
            helper.assertValueEqual(progress(helper, a, "tc_big", 0), 4L, "a stayed");
            helper.assertValueEqual(API.playerCounter(a, TC) + API.playerCounter(b, TC), 10L, "values apart");
        }
        helper.succeed();
    }

    /** Work completed while offline waits until the player reports to the giver. */
    @GameTest(template = "empty")
    public static void playerCounterCompletesWhileOffline(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a"); // a fake player is never in the player list: offline for the engine
        {
            MinecraftServer server = server(helper);
            accept(helper, a, "tc_q");
            API.setPlayerCounter(server, a.getUUID(), TC, 3);
            assertStatus(helper, a, "tc_q", QuestStatus.ACTIVE);
            helper.assertTrue(QuestStates.unclaimed(server, a.getUUID()).isEmpty(), "no reward before the report");
            QuestRuntime.onLogin(a);
            helper.assertValueEqual(count(a, Items.EMERALD), 0, "login is not a hand-in");
            Delivery.deliver(a, "test_en_npc", E + "tc_q");
            assertStatus(helper, a, "tc_q", QuestStatus.COMPLETED);
            helper.assertValueEqual(count(a, Items.EMERALD), 1, "reward on hand-in");
        }
        helper.succeed();
    }

    /** Stored in frontier_quests.dat under player_counters (older worlds: team_counters); a zero is not stored. */
    @GameTest(template = "empty")
    public static void playerCountersRoundTrip(GameTestHelper helper) {
        MinecraftServer server = server(helper);
        HolderLookup.Provider registries = server.registryAccess();
        QuestProgress prog = QuestProgress.get(server);
        UUID player = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        ResourceLocation second = ResourceLocation.parse("test_en:second");
        helper.assertTrue(prog.setPlayerCounter(player, TC, 11), "set");
        helper.assertTrue(!prog.setPlayerCounter(player, TC, 11), "same value: no change");
        helper.assertTrue(prog.setPlayerCounter(player, second, 2) && prog.setPlayerCounter(other, TC, 7), "more");
        helper.assertValueEqual(prog.playerCounters(player).size(), 2, "two counters of one player");
        helper.assertValueEqual(prog.playerCounter(UUID.randomUUID(), TC), 0L, "unknown player: 0");

        CompoundTag saved = prog.save(new CompoundTag(), registries);
        helper.assertTrue(saved.getCompound("player_counters").getCompound(player.toString()).getLong(TC.toString()) == 11L, "written under player_counters");
        QuestProgress loaded = QuestProgress.load(saved, registries);
        helper.assertTrue(saved.equals(loaded.save(new CompoundTag(), registries)), "save(load(save)) is the same data");
        helper.assertValueEqual(loaded.playerCounter(player, TC), 11L, "value");
        helper.assertValueEqual(loaded.playerCounter(player, second), 2L, "second value");
        helper.assertValueEqual(loaded.playerCounter(other, TC), 7L, "other player");
        helper.assertValueEqual(loaded.counter(TC), prog.counter(TC), "global counters are not mixed in");

        // a world saved before: the same data under team_counters (each entry had the player's id)
        CompoundTag old = saved.copy();
        old.put("team_counters", old.get("player_counters"));
        old.remove("player_counters");
        helper.assertValueEqual(QuestProgress.load(old, registries).playerCounter(player, TC), 11L, "read from team_counters");

        helper.assertTrue(prog.setPlayerCounter(player, TC, 0) && prog.setPlayerCounter(player, second, 0), "set to zero");
        helper.assertTrue(prog.playerCounters(player).isEmpty(), "zero is not stored");
        helper.assertTrue(!prog.save(new CompoundTag(), registries).getCompound("player_counters").contains(player.toString()), "and the empty player is not saved");
        prog.setPlayerCounter(other, TC, 0);
        helper.succeed();
    }

    /** The index finds counter tasks by counter id, both scopes, and forgets them with the quest. */
    @GameTest(template = "empty")
    public static void counterIndexByIdAndScope(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            ResourceLocation unrelated = ResourceLocation.parse("test_en:unrelated");
            accept(helper, a, "tc_q");
            accept(helper, a, "tc_global");
            ActiveTasks idx = QuestRuntime.index(server(helper));
            ActiveTasks.Entry own = entryOf(idx, "tc_q");
            ActiveTasks.Entry global = entryOf(idx, "tc_global");
            helper.assertTrue(own != null && ((CounterTask) own.def()).scope() == CounterTask.Scope.PLAYER, "player task indexed");
            helper.assertTrue(global != null && ((CounterTask) global.def()).scope() == CounterTask.Scope.GLOBAL, "global task indexed");
            helper.assertTrue(idx.counterEntries(unrelated).isEmpty(), "another counter id finds nothing");
            helper.assertValueEqual(idx.entries(CounterTask.TYPE, a.getUUID()).size(), 2, "still under its task type");
            QuestStates.abandon(a, E + "tc_q");
            QuestStates.abandon(a, E + "tc_global");
            helper.assertTrue(entryOf(QuestRuntime.index(server(helper)), "tc_q") == null
                    && entryOf(QuestRuntime.index(server(helper)), "tc_global") == null, "forgotten with the quests");
        }
        helper.succeed();
    }
}
