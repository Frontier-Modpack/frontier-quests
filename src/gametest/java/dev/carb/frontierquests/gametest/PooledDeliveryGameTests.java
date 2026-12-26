package dev.carb.frontierquests.gametest;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.PooledDelivery;
import dev.carb.frontierquests.progress.*;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.Colony;
import java.util.*;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.ColonyMember;
import dev.carb.frontierquests.api.quest.AcceptResult;

@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public final class PooledDeliveryGameTests {
    private static final String ID = "test_pooled/delivery";

    @GameTest(template = "empty")
    public static void scalingAndMoneyConservation(GameTestHelper h) {
        h.assertValueEqual(PooledDelivery.scaled(5, .5, 2), 8L, "fractional demand rounds up");
        h.assertValueEqual(PooledDelivery.scaled(5, 0, 9), 5L, "no scaling without a fraction");
        UUID a = new UUID(0, 1), b = new UUID(0, 2), c = new UUID(0, 3);
        var shares = PooledDelivery.shares(10, Map.of(a, 4L, b, 2L, c, 1L));
        h.assertValueEqual(shares.get(a), 7, "largest contributor receives all rounding remainder");
        h.assertValueEqual(shares.get(b), 2, "other shares round down");
        h.assertValueEqual(shares.get(c), 1, "small contribution is retained");
        h.assertValueEqual(shares.values().stream().mapToInt(Integer::intValue).sum(), 10, "no money lost or created");
        var tie = PooledDelivery.shares(1, Map.of(a, 1L, b, 1L));
        h.assertValueEqual(tie.get(a), 1, "UUID settles ties deterministically");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void pooledValidation(GameTestHelper h) {
        var ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, h.getLevel().registryAccess());
        var line = com.google.gson.JsonParser.parseString("""
                {"title":"Invalid pools","giver":"test_rt_npc","quests":[
                  {"id":"pool_invalid/personal","title":"Personal","tasks":[
                    {"type":"deliver","item":"minecraft:wheat","pooled":true}]},
                  {"id":"pool_invalid/trigger","title":"Trigger","together":true,"tasks":[
                    {"type":"trigger","id":"test:go","pooled":true}]},
                  {"id":"pool_invalid/scaling","title":"Scaling","together":true,"tasks":[
                    {"type":"deliver","item":"minecraft:wheat","pooled":true,"per_colonist":-1}]},
                  {"id":"pool_invalid/kept","title":"Kept","together":true,"tasks":[
                    {"type":"deliver","item":"minecraft:wheat","pooled":true,"consume":false}]},
                  {"id":"pool_invalid/repeats","title":"Repeats","together":true,"repeat":{"cooldown":"7d"},"tasks":[
                    {"type":"deliver","item":"minecraft:wheat","pooled":true}]}
                ]}
                """);
        var book = dev.carb.frontierquests.quest.QuestLoader.compose(Map.of(FrontierQuests.id("pool_invalid"), line), ops);
        h.assertTrue(book.report().has("pool_invalid/personal", "pooled requires a together"), "personal pooled task rejected");
        h.assertTrue(book.report().has("pool_invalid/trigger", "pooled requires an item delivery"), "non-delivery pooled task rejected");
        h.assertTrue(book.report().has("pool_invalid/kept", "pooled deliveries must consume"), "a pooled delivery that keeps the goods is rejected");
        h.assertFalse(book.report().has("pool_invalid/repeats", "pooled"), "a repeatable together quest may pool its deliveries");
        h.assertTrue(book.report().errors().stream().anyMatch(issue -> issue.toString().contains("per_colonist")), "negative scaling rejected while decoding");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_pooled")
    public static void frozenWorldTotalsGiverClosingAndLateAcceptance(GameTestHelper h) {
        var server = h.getLevel().getServer();
        // mock players that earlier tests left online would count as colonists (the order of the batches is not fixed)
        for (ServerPlayer left : List.copyOf(server.getPlayerList().getPlayers())) server.getPlayerList().remove(left);
        for (ColonyMember member : Colony.members(server)) if (!member.online()) Colony.remove(server, member.id());
        var a = h.makeMockServerPlayerInLevel();
        var b = h.makeMockServerPlayerInLevel();
        List<ServerPlayer> players = new ArrayList<>(List.of(a, b));
        var quest = Quests.book().quest(ID);
        var data = QuestProgress.get(server);
        data.pools().remove(ID);
        try {
            QuestStates.give(a, ID);
            h.assertValueEqual(PooledDelivery.target(server, quest, 0), 6L, "first ACTIVE freezes two-colonist requirement");
            ItemStack rejected = new ItemStack(Items.WHEAT, 8);
            h.assertValueEqual(PooledDelivery.deliver(b, ID, 0, rejected, 8), 0, "unaccepted quest cannot receive goods");
            h.assertValueEqual(rejected.getCount(), 8, "rejected goods are untouched");
            ItemStack first = new ItemStack(Items.WHEAT);
            h.assertValueEqual(PooledDelivery.deliver(a, ID, 0, first, 1), 1, "first partial delivery");
            h.assertValueEqual(QuestStates.status(a, quest), QuestStatus.ACTIVE, "missing member prevents completion");
            QuestStates.give(b, ID);
            b.getInventory().add(new ItemStack(Items.WHEAT, 4));
            dev.carb.frontierquests.api.FrontierQuestsApi.get().deliver(b, "test_rt_npc", ID);
            h.assertValueEqual(QuestStates.progress(server, a.getUUID(), quest, 0), 5L,
                    "giver delivery and crate API share a single total");
            Colony.onLogin(b);
            server.getPlayerList().remove(b);
            Colony.onLogout(b);
            ItemStack excess = new ItemStack(Items.WHEAT, 9);
            h.assertValueEqual(PooledDelivery.deliver(a, ID, 0, excess, 9), 1, "accepts only outstanding amount");
            h.assertValueEqual(excess.getCount(), 8, "excess stays with depositor");
            h.assertValueEqual(QuestStates.status(a, quest), QuestStatus.ACTIVE, "a full pool does not close the quest by itself");
            dev.carb.frontierquests.api.FrontierQuestsApi.get().deliver(a, "test_rt_npc", ID);
            h.assertValueEqual(QuestStates.status(a, quest), QuestStatus.COMPLETED, "the owner closes it at the giver");
            h.assertValueEqual(QuestStates.status(server, b.getUUID(), quest), QuestStatus.ACTIVE, "an offline owner closes it on his own visit");
            PoolState pool = data.pools().get(ID);
            h.assertValueEqual(pool.contributions.get(a.getUUID()), 2L, "two deposits credited to first player");
            h.assertValueEqual(pool.taskContributions.get(0).get(b.getUUID()), 4L, "per-task contributions record second player");
            h.assertTrue(pool.pending.containsKey(b.getUUID()), "indivisible pool reward waits for offline largest contributor");
            var saved = data.save(new CompoundTag(), h.getLevel().registryAccess());
            var restored = QuestProgress.load(saved, h.getLevel().registryAccess());
            h.assertValueEqual(restored.pools().get(ID).targets.get(0), 6L, "frozen requirement survives reload");
            h.assertTrue(restored.pools().get(ID).pending.containsKey(b.getUUID()), "offline pool payment survives reload");
            h.assertTrue(restored.pools().get(ID).distributed, "allocation marker prevents repeat payouts");
            var c = h.makeMockServerPlayerInLevel();
            players.add(c);
            QuestStates.give(c, ID);
            h.assertValueEqual(PooledDelivery.target(server, quest, 0), 6L, "new colonist cannot resize the frozen pool");
            h.assertValueEqual(QuestStates.progress(server, c.getUUID(), quest, 0), 6L, "late acceptance sees the completed world work");
            h.assertValueEqual(QuestStates.status(c, quest), QuestStatus.ACTIVE, "and still goes back to the giver");
            dev.carb.frontierquests.api.FrontierQuestsApi.get().deliver(c, "test_rt_npc", ID);
            h.assertValueEqual(QuestStates.status(c, quest), QuestStatus.COMPLETED, "who brought nothing closes it at the giver");
            h.assertValueEqual(c.getInventory().countItem(Items.IRON_NUGGET), 2, "late acceptor receives fixed reward");
            h.assertFalse(pool.pending.containsKey(c.getUUID()), "late acceptor cannot receive or replay pool reward");
        } finally {
            for (ServerPlayer player : players) {
                QuestStates.reset(server, player.getUUID(), ID);
                server.getPlayerList().remove(player);
                Colony.remove(server, player.getUUID());
            }
            data.pools().remove(ID);
            data.setDirty();
        }
        h.succeed();
    }

    private static final String HAND_MADE = "test_pooled/hand_made";

    /**
     * A shared delivery with {@code made_by_self}: each player pours into the common total only what
     * his own hands made, at the giver and at the crate, and uses up his own credit; bought loaves stay in the pocket and
     * the Deliver button does not count them; the total is the same for everybody.
     */
    @GameTest(template = "empty", batch = "frontier_quests_pooled")
    public static void sharedHandMadeTakesEachPlayersOwnWork(GameTestHelper h) {
        var server = h.getLevel().getServer();
        for (ServerPlayer left : List.copyOf(server.getPlayerList().getPlayers())) server.getPlayerList().remove(left);
        for (ColonyMember member : Colony.members(server)) if (!member.online()) Colony.remove(server, member.id());
        var a = h.makeMockServerPlayerInLevel();
        var b = h.makeMockServerPlayerInLevel();
        var api = dev.carb.frontierquests.api.FrontierQuestsApi.get();
        var quest = Quests.book().quest(HAND_MADE);
        var data = QuestProgress.get(server);
        data.pools().remove(HAND_MADE);
        try {
            h.assertTrue(quest.tasks().get(0).pooled(), "the hand-made delivery is shared");
            h.assertFalse(Quests.book().report().has(HAND_MADE, "made_by_self"), "the validator accepts made_by_self on a shared delivery");
            h.assertValueEqual(QuestStates.accept(a, HAND_MADE), AcceptResult.OK, "a takes it");
            h.assertValueEqual(QuestStates.accept(b, HAND_MADE), AcceptResult.OK, "b takes it");
            a.getInventory().add(new ItemStack(Items.BREAD, 3));
            api.madeByHand(a, new ItemStack(Items.BREAD, 2));
            h.assertValueEqual(preview(api, a).have(), 2L, "the Deliver button counts only a's own loaves");
            api.deliver(a, "test_rt_npc", HAND_MADE);
            h.assertValueEqual(QuestStates.progress(server, b.getUUID(), quest, 0), 2L, "b sees the two loaves a baked");
            h.assertValueEqual(a.getInventory().countItem(Items.BREAD), 1, "the bought loaf stays with a");
            h.assertValueEqual(api.madeByHand(a, Items.BREAD), 0L, "a's credit is used up");
            h.assertValueEqual(preview(api, a).have(), 0L, "the bought loaf is not offered any more");

            // b at the crate: one loaf of his own, one from somebody else
            h.assertTrue(PooledDelivery.remaining(b, List.of(HAND_MADE)).getFirst().madeBySelf(), "the crate knows the need is hand-made");
            api.madeByHand(b, new ItemStack(Items.BREAD, 1));
            ItemStack crate = new ItemStack(Items.BREAD, 2);
            h.assertValueEqual(PooledDelivery.deliver(b, HAND_MADE, 0, crate, 2), 1, "the crate takes only b's own loaf");
            h.assertValueEqual(crate.getCount(), 1, "the other loaf goes back to b");
            h.assertValueEqual(api.madeByHand(b, Items.BREAD), 0L, "b's credit is used up");
            h.assertValueEqual(QuestStates.progress(server, a.getUUID(), quest, 0), 3L, "one common total");

            api.madeByHand(a, new ItemStack(Items.BREAD, 1));
            api.deliver(a, "test_rt_npc", HAND_MADE);
            h.assertValueEqual(QuestStates.progress(server, b.getUUID(), quest, 0), 4L, "the shared total is full");
            h.assertValueEqual(data.pools().get(HAND_MADE).contributions.get(a.getUUID()), 3L, "a's own loaves are his share");
            h.assertValueEqual(data.pools().get(HAND_MADE).contributions.get(b.getUUID()), 1L, "b's own loaf is his");
        } finally {
            for (ServerPlayer player : List.of(a, b)) {
                QuestStates.reset(server, player.getUUID(), HAND_MADE);
                server.getPlayerList().remove(player);
                Colony.remove(server, player.getUUID());
            }
            data.pools().remove(HAND_MADE);
            data.setDirty();
        }
        h.succeed();
    }

    private static dev.carb.frontierquests.api.quest.TaskPreview preview(dev.carb.frontierquests.api.FrontierQuestsApi api, ServerPlayer player) {
        return api.deliverPreview(player, "test_rt_npc").stream().filter(p -> p.quest().id().equals(HAND_MADE))
                .findFirst().orElseThrow().tasks().getFirst();
    }

    private static final String WEEKLY = "test_pooled/weekly";

    /**
     * A repeatable together quest pools each run on its own: one brings the goods and the other closes
     * without bringing anything; after the cooldown the next run asks for the goods again; who is still finishing a run
     * when the next one opens closes it on what was mirrored into his state; the pool reward is paid once per run.
     */
    @GameTest(template = "empty", batch = "frontier_quests_pooled")
    public static void repeatablePoolsEachRunOnItsOwn(GameTestHelper h) {
        var server = h.getLevel().getServer();
        for (ServerPlayer left : List.copyOf(server.getPlayerList().getPlayers())) server.getPlayerList().remove(left);
        for (ColonyMember member : Colony.members(server)) if (!member.online()) Colony.remove(server, member.id());
        var a = h.makeMockServerPlayerInLevel();
        var b = h.makeMockServerPlayerInLevel();
        var quest = Quests.book().quest(WEEKLY);
        var api = dev.carb.frontierquests.api.FrontierQuestsApi.get();
        var data = QuestProgress.get(server);
        data.pools().remove(WEEKLY);
        var clock = new QuestStateGameTests.TestClock();
        long cooldown = quest.repeat().orElseThrow().cooldownTicks().orElseThrow();
        QuestStates.setClock(clock);
        try {
            h.assertTrue(quest.tasks().get(0).pooled(), "a repeatable together quest pools its delivery by default");
            clock.gameTime = 1000;
            // first run: a brings the wheat, b closes without bringing anything
            h.assertValueEqual(QuestStates.accept(a, WEEKLY), AcceptResult.OK, "a takes the first run");
            h.assertValueEqual(QuestStates.accept(b, WEEKLY), AcceptResult.OK, "b takes the first run");
            long first = PooledDelivery.target(server, quest, 0);
            a.getInventory().add(new ItemStack(Items.WHEAT, (int) first));
            api.deliver(a, "test_rt_npc", WEEKLY);
            h.assertValueEqual(QuestStates.status(a, quest), QuestStatus.COMPLETED, "a closes the first run");
            h.assertValueEqual(QuestStates.progress(server, b.getUUID(), quest, 0), first, "b sees the shared goods");
            api.deliver(b, "test_rt_npc", WEEKLY);
            h.assertValueEqual(QuestStates.status(b, quest), QuestStatus.COMPLETED, "b closes it without bringing anything");
            h.assertValueEqual(a.getInventory().countItem(Items.DIAMOND), 1, "the pool reward goes to who brought the goods");
            h.assertValueEqual(b.getInventory().countItem(Items.DIAMOND), 0, "and only to him");
            h.assertValueEqual(b.getInventory().countItem(Items.IRON_NUGGET), 1, "b gets the fixed reward");

            // second run, after the cooldown: the pool starts empty
            clock.gameTime += cooldown;
            h.assertValueEqual(QuestStates.accept(a, WEEKLY), AcceptResult.OK, "a takes the second run");
            h.assertValueEqual(QuestStates.progress(server, a.getUUID(), quest, 0), 0L, "the second run starts from nothing");
            PoolState pool = data.pools().get(WEEKLY);
            h.assertValueEqual(pool.edition, 1, "the second run has its own pool");
            h.assertFalse(pool.distributed, "and has shared out nothing yet");
            h.assertValueEqual(QuestStates.accept(b, WEEKLY), AcceptResult.OK, "b takes the second run");
            api.deliver(b, "test_rt_npc", WEEKLY);
            h.assertValueEqual(QuestStates.status(b, quest), QuestStatus.ACTIVE, "the second run asks for the goods again");
            long second = PooledDelivery.target(server, quest, 0);
            a.getInventory().add(new ItemStack(Items.WHEAT, (int) second));
            api.deliver(a, "test_rt_npc", WEEKLY);
            h.assertValueEqual(QuestStates.status(a, quest), QuestStatus.COMPLETED, "a closes the second run");
            h.assertValueEqual(a.getInventory().countItem(Items.DIAMOND), 2, "one pool reward per run");

            // third run opened by a while b has not closed the second one yet
            clock.gameTime += cooldown;
            h.assertValueEqual(QuestStates.accept(a, WEEKLY), AcceptResult.OK, "a takes the third run");
            h.assertValueEqual(QuestStates.progress(server, a.getUUID(), quest, 0), 0L, "the goods of the second run do not fill the third");
            h.assertTrue(PooledDelivery.detached(server, quest, b.getUUID()), "b is still on the second run");
            h.assertValueEqual(QuestStates.progress(server, b.getUUID(), quest, 0), second, "and keeps its shared goods");
            h.assertTrue(PooledDelivery.remaining(b, List.of(WEEKLY)).isEmpty(), "b has nothing left to bring");
            ItemStack wheat = new ItemStack(Items.WHEAT, 5);
            h.assertValueEqual(PooledDelivery.deliver(b, WEEKLY, 0, wheat, 5), 0, "b's goods do not go to the third run");
            b.getInventory().add(wheat);
            api.deliver(b, "test_rt_npc", WEEKLY);
            h.assertValueEqual(QuestStates.status(b, quest), QuestStatus.COMPLETED, "b closes the second run");
            h.assertValueEqual(b.getInventory().countItem(Items.WHEAT), 5, "without giving anything");
            h.assertValueEqual(QuestStates.state(b, quest).completions(), 2, "two runs for b");
            pool = data.pools().get(WEEKLY);
            h.assertFalse(pool.distributed, "closing an old run does not share out the new pool");
            h.assertTrue(pool.pending.isEmpty(), "and pays no pool reward twice");
            h.assertValueEqual(b.getInventory().countItem(Items.DIAMOND), 0, "b never brought goods");
            var restored = QuestProgress.load(data.save(new CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
            h.assertValueEqual(restored.pools().get(WEEKLY).edition, 2, "the run of the pool survives a reload");
            h.assertValueEqual(restored.state(a.getUUID(), WEEKLY).poolEdition(), 2, "and so does the run of each state");
        } finally {
            QuestStates.setClock(QuestStates.WORLD_CLOCK);
            for (ServerPlayer player : List.of(a, b)) {
                QuestStates.reset(server, player.getUUID(), WEEKLY);
                server.getPlayerList().remove(player);
                Colony.remove(server, player.getUUID());
            }
            data.pools().remove(WEEKLY);
            data.setDirty();
        }
        h.succeed();
    }
}
