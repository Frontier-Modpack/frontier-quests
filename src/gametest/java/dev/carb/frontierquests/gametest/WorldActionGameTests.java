package dev.carb.frontierquests.gametest;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.runtime.WorldActionTasks;
import dev.carb.frontierquests.runtime.QuestRuntime;
import dev.carb.frontierquests.runtime.Delivery;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import dev.carb.frontierquests.api.quest.AcceptResult;

@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class WorldActionGameTests {
    private static final String ROOT = "test_world_actions/";

    private static void accept(GameTestHelper h, ServerPlayer p, String id) {
        h.assertValueEqual(QuestStates.accept(p, ROOT + id), AcceptResult.OK, "accept " + id);
    }

    @GameTest(template = "empty", batch = "frontier_quests_world_actions")
    public static void successfulShopTransactionsTrackDirectionShopItemAndQuantity(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            accept(h, p, "buy");
            accept(h, p, "sell");
            WorldActionTasks.traded(p, "frontier:other", new ItemStack(Items.BREAD, 3), 3, false);
            WorldActionTasks.traded(p, "frontier:test_shop", new ItemStack(Items.WHEAT, 2), 2, false);
            WorldActionTasks.traded(p, "frontier:test_shop", new ItemStack(Items.BREAD, 2), 2, false);
            h.assertValueEqual(QuestStates.status(p, ROOT + "buy"), QuestStatus.ACTIVE, "buy filters and counts output");
            WorldActionTasks.traded(p, "frontier:test_shop", new ItemStack(Items.BREAD, 3), 3, false);
            Delivery.deliver(p, "test_vendor", ROOT + "buy");
            h.assertValueEqual(QuestStates.status(p, ROOT + "buy"), QuestStatus.COMPLETED, "buy completes on output quantity");

            WorldActionTasks.traded(p, "export_depot", new ItemStack(Items.WHEAT, 1), 1, true);
            h.assertValueEqual(QuestStates.status(p, ROOT + "sell"), QuestStatus.ACTIVE, "sell accumulates actual sold input");
            WorldActionTasks.traded(p, "export_depot", new ItemStack(Items.WHEAT, 1), 1, true);
            Delivery.deliver(p, "test_vendor", ROOT + "sell");
            h.assertValueEqual(QuestStates.status(p, ROOT + "sell"), QuestStatus.COMPLETED, "sell completes on quantity");
        } finally {
            p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_world_actions")
    public static void regionProviderReturnsStateValue(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        WorldActionTasks.RegionProvider previous = WorldActionTasks.regionProvider();
        try {
            WorldActionTasks.setRegionProvider((player, id) -> player == p && id.equals("millbrook"));
            h.assertValueEqual(WorldActionTasks.regionValue(p, "millbrook"), 1L, "inside configured region");
            h.assertValueEqual(WorldActionTasks.regionValue(p, "other"), 0L, "outside configured region");
        } finally {
            WorldActionTasks.setRegionProvider(previous);
            p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_world_actions")
    public static void checkmarkRequiresActiveCorrectTaskAndSequenceOrder(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        WorldActionTasks.RegionProvider previous = WorldActionTasks.regionProvider();
        try {
            h.assertTrue(!WorldActionTasks.checkmark(p, ROOT + "checkmark", 0), "cannot mark an unaccepted quest");
            accept(h, p, "checkmark");
            h.assertTrue(!WorldActionTasks.checkmark(p, ROOT + "checkmark", 1), "rejects a task index outside the quest");
            h.assertTrue(WorldActionTasks.checkmark(p, ROOT + "checkmark", 0), "active checkmark advances");
            Delivery.deliver(p, "test_vendor", ROOT + "checkmark");
            h.assertValueEqual(QuestStates.status(p, ROOT + "checkmark"), QuestStatus.COMPLETED, "checkmark completes quest");

            accept(h, p, "checkmark_sequence");
            h.assertTrue(!WorldActionTasks.checkmark(p, ROOT + "checkmark_sequence", 1), "sequence cannot skip its first task");
            QuestRuntime.trigger(p, ResourceLocation.parse("test_world_actions:ready"));
            h.assertTrue(!WorldActionTasks.checkmark(p, ROOT + "checkmark_sequence", 0), "rejects a non-checkmark task");
            h.assertTrue(WorldActionTasks.checkmark(p, ROOT + "checkmark_sequence", 1), "current sequence checkmark advances");
            Delivery.deliver(p, "test_vendor", ROOT + "checkmark_sequence");
            h.assertValueEqual(QuestStates.status(p, ROOT + "checkmark_sequence"), QuestStatus.COMPLETED, "sequence completes");

            accept(h, p, "checkmark_delivery");
            h.assertTrue(WorldActionTasks.checkmark(p, ROOT + "checkmark_delivery", 0), "checkmark advances mixed delivery quest");
            h.assertValueEqual(QuestStates.status(p, ROOT + "checkmark_delivery"), QuestStatus.ACTIVE,
                    "checkmark cannot bypass delivery completion");

            WorldActionTasks.setRegionProvider((player, id) -> player == p && id.equals("millbrook"));
            accept(h, p, "checkmark_region_sequence");
            h.assertTrue(WorldActionTasks.checkmark(p, ROOT + "checkmark_region_sequence", 0), "checkmark opens next state step");
            Delivery.deliver(p, "test_vendor", ROOT + "checkmark_region_sequence");
            h.assertValueEqual(QuestStates.status(p, ROOT + "checkmark_region_sequence"), QuestStatus.COMPLETED,
                    "settle immediately counts the next region state task");
        } finally {
            WorldActionTasks.setRegionProvider(previous);
            p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }
}
