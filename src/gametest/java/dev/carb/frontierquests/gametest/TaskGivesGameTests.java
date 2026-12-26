package dev.carb.frontierquests.gametest;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.QuestRuntime;
import dev.carb.frontierquests.registry.QuestComponents;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import dev.carb.frontierquests.api.quest.AbandonResult;
import dev.carb.frontierquests.api.quest.AcceptResult;

/** The {@code gives} of a task: the player gets the item when that task is completed, once per run of the quest. */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class TaskGivesGameTests {
    private static final String Q = "test_runtime/gives_q";

    @GameTest(template = "empty", batch = "frontier_quests_gives")
    public static void taskGivesItsItemOnce(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        try {
            var quest = Quests.book().quest(Q);
            helper.assertTrue(quest.tasks().get(0).gives().isPresent(), "the task has a gives");
            helper.assertTrue(quest.tasks().get(1).gives().isEmpty(), "the other one has none");
            helper.assertValueEqual(QuestStates.accept(player, Q), AcceptResult.OK, "taken");
            helper.assertValueEqual(count(player), 0, "nothing before the task is done");
            QuestStates.setProgress(player.server, player.getUUID(), quest, 1, 1);
            helper.assertValueEqual(count(player), 0, "a task without gives gives nothing");
            QuestStates.setProgress(player.server, player.getUUID(), quest, 0, 1);
            helper.assertValueEqual(count(player), 2, "the task gives its item");
            QuestStates.setProgress(player.server, player.getUUID(), quest, 0, 0);
            QuestStates.setProgress(player.server, player.getUUID(), quest, 0, 1);
            helper.assertValueEqual(count(player), 2, "completed again: not given twice");
        } finally {
            player.server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    /** Dropped and taken again in the same run: the task does not give its item twice. */
    @GameTest(template = "empty", batch = "frontier_quests_gives")
    public static void taskGivesNotAgainAfterAbandon(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        try {
            var quest = Quests.book().quest(Q);
            helper.assertValueEqual(QuestStates.accept(player, Q), AcceptResult.OK, "taken");
            QuestStates.setProgress(player.server, player.getUUID(), quest, 0, 1);
            helper.assertValueEqual(count(player), 2, "the task gives its item");
            helper.assertValueEqual(QuestStates.abandon(player, Q), AbandonResult.OK, "abandoned");
            helper.assertValueEqual(QuestStates.accept(player, Q), AcceptResult.OK, "taken again");
            QuestStates.setProgress(player.server, player.getUUID(), quest, 0, 1);
            helper.assertValueEqual(count(player), 2, "done again: not given twice");
        } finally {
            player.server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    /** A talk gift lost before its deliver task: talking to the giver again hands another, only while it is missing. */
    @GameTest(template = "empty", batch = "frontier_quests_gives")
    public static void lostGiftIsGivenAgain(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        String id = "test_runtime/lost_gift_q";
        try {
            var quest = Quests.book().quest(id);
            helper.assertValueEqual(QuestStates.accept(player, id), AcceptResult.OK, "taken");
            helper.assertTrue(QuestRuntime.giveLostGift(player, "test_rt_npc").isEmpty(), "nothing given before the talk");
            QuestStates.setProgress(player.server, player.getUUID(), quest, 0, 1);
            helper.assertValueEqual(count(player), 1, "the talk gives the paper");
            helper.assertTrue(QuestRuntime.giveLostGift(player, "test_rt_npc").isEmpty(), "still held: nothing more");
            player.getInventory().clearContent();
            helper.assertTrue(QuestRuntime.giveLostGift(player, "someone_else").isEmpty(), "another giver gives nothing");
            helper.assertTrue(QuestRuntime.giveLostGift(player, "test_rt_npc").isPresent(), "lost: given again");
            helper.assertValueEqual(count(player), 1, "one paper again");
            helper.assertTrue(QuestRuntime.giveLostGift(player, "test_rt_npc").isEmpty(), "held again: nothing more");
        } finally {
            player.server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    /** The item a talk task hands over for a later deliver task is not for eating: it counts, and it can be eaten once the quest is over. */
    @GameTest(template = "empty", batch = "frontier_quests_gives")
    public static void giftMeantForDeliveryCannotBeUsed(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        String id = "test_runtime/meant_for_q";
        try {
            var quest = Quests.book().quest(id);
            helper.assertValueEqual(QuestStates.accept(player, id), AcceptResult.OK, "taken");
            QuestStates.setProgress(player.server, player.getUUID(), quest, 0, 1);
            ItemStack bread = player.getInventory().items.stream().filter(s -> s.is(Items.BREAD)).findFirst().orElse(ItemStack.EMPTY);
            helper.assertTrue(!bread.isEmpty(), "the task gave the bread");
            helper.assertTrue(bread.has(QuestComponents.MEANT_FOR.get()), "the bread carries the mark");
            helper.assertTrue(useStarts(player, bread).isCanceled(), "it cannot be eaten while the delivery waits");
            var deliver = (dev.carb.frontierquests.api.task.DeliverTask) quest.tasks().get(1).def();
            helper.assertValueEqual(deliver.count(player), 1L, "the marked bread still counts for the delivery");
            helper.assertTrue(!useStarts(player, new ItemStack(Items.BREAD)).isCanceled(), "other bread is eaten as usual");
            helper.assertValueEqual(QuestStates.abandon(player, id), AbandonResult.OK, "abandoned");
            helper.assertTrue(!useStarts(player, bread).isCanceled(), "the quest is over: the bread can be eaten");
        } finally {
            player.server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    private static LivingEntityUseItemEvent.Start useStarts(ServerPlayer player, ItemStack stack) {
        return NeoForge.EVENT_BUS.post(new LivingEntityUseItemEvent.Start(player, stack, 32));
    }

    private static int count(ServerPlayer player) {
        int n = 0;
        for (ItemStack stack : player.getInventory().items)
            if (stack.is(Items.PAPER))
                n += stack.getCount();
        return n;
    }
}
