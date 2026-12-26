package dev.carb.frontierquests.gametest;

import com.mojang.authlib.GameProfile;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.event.DepositHarvestedEvent;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.QuestRuntime;
import dev.carb.frontierquests.runtime.Delivery;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import dev.carb.frontierquests.api.quest.AcceptResult;

/** Exercise the registered NeoForge listeners, with real mock players and automation fake players. */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class ActionGameTests {
    private static void status(GameTestHelper h, ServerPlayer p, String id, QuestStatus expected) {
        h.assertValueEqual(QuestStates.status(p, "test_actions/" + id), expected, id);
    }

    private static void accept(GameTestHelper h, ServerPlayer p, String id) {
        h.assertValueEqual(QuestStates.accept(p, "test_actions/" + id), AcceptResult.OK, "accept " + id);
    }

    private static void blockStatus(GameTestHelper h, ServerPlayer p, String id, QuestStatus expected) {
        h.assertValueEqual(QuestStates.status(p, "test_blocks/" + id), expected, id);
    }

    private static void acceptBlock(GameTestHelper h, ServerPlayer p, String id) {
        h.assertValueEqual(QuestStates.accept(p, "test_blocks/" + id), AcceptResult.OK, "accept " + id);
    }

    private static void craft(ServerPlayer p, ItemStack stack) {
        NeoForge.EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(p, stack,
                new TransientCraftingContainer(p.inventoryMenu, 2, 2)));
    }

    @GameTest(template = "empty", batch = "frontier_quests_actions")
    public static void killFiltersWeaponVictimAndCancellation(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            var zombie = EntityType.ZOMBIE.create(h.getLevel());
            p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            NeoForge.EVENT_BUS.post(new LivingDeathEvent(zombie, p.damageSources().playerAttack(p)));
            accept(h, p, "kill"); // kills before acceptance do not count
            var canceled = new LivingDeathEvent(zombie, p.damageSources().playerAttack(p));
            canceled.setCanceled(true);
            NeoForge.EVENT_BUS.post(canceled);
            NeoForge.EVENT_BUS.post(new LivingDeathEvent(EntityType.COW.create(h.getLevel()), p.damageSources().playerAttack(p)));
            p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SWORD));
            NeoForge.EVENT_BUS.post(new LivingDeathEvent(zombie, p.damageSources().playerAttack(p)));
            p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            NeoForge.EVENT_BUS.post(new LivingDeathEvent(zombie, p.damageSources().generic()));
            NeoForge.EVENT_BUS.post(new LivingDeathEvent(zombie, p.damageSources().playerAttack(p)));
            status(h, p, "kill", QuestStatus.ACTIVE);
            NeoForge.EVENT_BUS.post(new LivingDeathEvent(zombie,
                    p.damageSources().arrow(new Arrow(EntityType.ARROW, h.getLevel()), p)));
            Delivery.deliver(p, "test_rt_npc", "test_actions/kill");
            status(h, p, "kill", QuestStatus.COMPLETED); // projectile owner gets credit too
        } finally {
            p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_actions")
    public static void craftCountsOutputAndTagsOnlyAfterAcceptance(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            craft(p, new ItemStack(Items.OAK_PLANKS, 4));
            accept(h, p, "craft");
            craft(p, new ItemStack(Items.STICK, 64));
            NeoForge.EVENT_BUS.post(new PlayerEvent.ItemSmeltedEvent(p, new ItemStack(Items.OAK_PLANKS, 64)));
            NeoForge.EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(p, new ItemStack(Items.OAK_PLANKS, 64), new SimpleContainer(4)));
            craft(p, new ItemStack(Items.OAK_PLANKS, 4));
            status(h, p, "craft", QuestStatus.ACTIVE);
            craft(p, new ItemStack(Items.BIRCH_PLANKS, 4));
            Delivery.deliver(p, "test_rt_npc", "test_actions/craft");
            status(h, p, "craft", QuestStatus.COMPLETED);
        } finally {
            p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_actions")
    public static void inventoryCraftingCountsNormalAndShiftClickExactlyOnce(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            accept(h, p, "craft");
            var menu = p.inventoryMenu;
            var quest = Quests.book().quest("test_actions/craft");
            var owner = p.getUUID();
            menu.getSlot(1).set(new ItemStack(Items.OAK_LOG, 2));
            h.assertValueEqual(menu.getSlot(0).getItem().getCount(), 4, "one log produces four planks");

            // Normal pickup calls the actual result slot's remove/onTake path and posts ItemCraftedEvent.
            menu.clicked(0, 0, ClickType.PICKUP, p);
            h.assertValueEqual(QuestStates.progress(p.server, owner, quest, 0), 4L, "normal pickup contributes four");
            status(h, p, "craft", QuestStatus.ACTIVE);
            menu.setCarried(ItemStack.EMPTY);

            // Shift pickup takes the second result through InventoryMenu.quickMoveStack.
            h.assertTrue(!menu.quickMoveStack(p, 0).isEmpty(), "shift-click takes the second result");
            h.assertValueEqual(QuestStates.progress(p.server, owner, quest, 0), 8L, "two real crafts contribute exactly eight");
            Delivery.deliver(p, "test_rt_npc", "test_actions/craft");
            status(h, p, "craft", QuestStatus.COMPLETED);
        } finally {
            p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_actions")
    public static void craftRespectsSequence(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            accept(h, p, "sequence");
            craft(p, new ItemStack(Items.STICK, 4));
            QuestRuntime.trigger(p, ResourceLocation.parse("test_actions:go"));
            status(h, p, "sequence", QuestStatus.ACTIVE);
            craft(p, new ItemStack(Items.STICK, 4));
            Delivery.deliver(p, "test_rt_npc", "test_actions/sequence");
            status(h, p, "sequence", QuestStatus.COMPLETED);
        } finally {
            p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_actions")
    public static void machinesDoNotCraftOrKillForQuests(GameTestHelper h) {
        ServerPlayer p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "action-machine"));
        QuestStates.give(p, "test_actions/craft", true);
        QuestStates.give(p, "test_actions/kill", true);
        craft(p, new ItemStack(Items.OAK_PLANKS, 64));
        p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        for (int i = 0; i < 2; i++)
            NeoForge.EVENT_BUS.post(new LivingDeathEvent(EntityType.ZOMBIE.create(h.getLevel()), p.damageSources().playerAttack(p)));
        status(h, p, "craft", QuestStatus.ACTIVE);
        status(h, p, "kill", QuestStatus.ACTIVE);
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_actions")
    public static void playersContributeOnlyToTheirOwnQuests(GameTestHelper h) {
        ServerPlayer a = h.makeMockServerPlayerInLevel();
        ServerPlayer b = h.makeMockServerPlayerInLevel();
        try {
            accept(h, a, "craft");
            accept(h, b, "craft");
            acceptBlock(h, a, "break_block");
            craft(a, new ItemStack(Items.OAK_PLANKS, 8));
            for (int i = 0; i < 2; i++)
                NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(h.getLevel(), new BlockPos(1, 1, 1), Blocks.STONE.defaultBlockState(), a));
            NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(h.getLevel(), new BlockPos(1, 1, 1), Blocks.STONE.defaultBlockState(), b));
            Delivery.deliver(a, "test_rt_npc", "test_actions/craft");
            status(h, a, "craft", QuestStatus.COMPLETED);
            status(h, b, "craft", QuestStatus.ACTIVE);
            Delivery.deliver(a, "test_rt_npc", "test_blocks/break_block");
            blockStatus(h, a, "break_block", QuestStatus.COMPLETED);
            blockStatus(h, b, "break_block", QuestStatus.OFFERED);
        } finally {
            a.server.getPlayerList().remove(a);
            b.server.getPlayerList().remove(b);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_actions")
    public static void useBlockFiltersServerHandItemPositionAndCancellation(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            acceptBlock(h, p, "use_block");
            BlockPos wanted = new BlockPos(0, 0, 0);
            h.getLevel().setBlock(wanted, Blocks.STONE_BUTTON.defaultBlockState(), 3);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            var wrongPos = new PlayerInteractEvent.RightClickBlock(p, net.minecraft.world.InteractionHand.MAIN_HAND,
                    wanted.offset(1, 0, 0), new BlockHitResult(wanted.getCenter(), Direction.UP, wanted.offset(1, 0, 0), false));
            NeoForge.EVENT_BUS.post(wrongPos);
            var wrongItem = new PlayerInteractEvent.RightClickBlock(p, net.minecraft.world.InteractionHand.MAIN_HAND,
                    wanted, new BlockHitResult(wanted.getCenter(), Direction.UP, wanted, false));
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.DIRT));
            NeoForge.EVENT_BUS.post(wrongItem);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            var canceled = new PlayerInteractEvent.RightClickBlock(p, net.minecraft.world.InteractionHand.MAIN_HAND,
                    wanted, new BlockHitResult(wanted.getCenter(), Direction.UP, wanted, false));
            canceled.setCanceled(true);
            NeoForge.EVENT_BUS.post(canceled);
            var offhand = new PlayerInteractEvent.RightClickBlock(p, net.minecraft.world.InteractionHand.OFF_HAND,
                    wanted, new BlockHitResult(wanted.getCenter(), Direction.UP, wanted, false));
            NeoForge.EVENT_BUS.post(offhand);
            blockStatus(h, p, "use_block", QuestStatus.ACTIVE);
            var success = new PlayerInteractEvent.RightClickBlock(p, net.minecraft.world.InteractionHand.MAIN_HAND,
                    wanted, new BlockHitResult(wanted.getCenter(), Direction.UP, wanted, false));
            NeoForge.EVENT_BUS.post(success);
            Delivery.deliver(p, "test_rt_npc", "test_blocks/use_block");
            blockStatus(h, p, "use_block", QuestStatus.COMPLETED);
        } finally {
            p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_actions")
    public static void breakPlaceAndDepositHarvestRespectEvents(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            acceptBlock(h, p, "break_block");
            NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(h.getLevel(), new BlockPos(1, 1, 1), Blocks.DIRT.defaultBlockState(), p));
            var canceledBreak = new BlockEvent.BreakEvent(h.getLevel(), new BlockPos(1, 1, 1), Blocks.STONE.defaultBlockState(), p);
            canceledBreak.setCanceled(true);
            NeoForge.EVENT_BUS.post(canceledBreak);
            blockStatus(h, p, "break_block", QuestStatus.ACTIVE);
            NeoForge.EVENT_BUS.post(new DepositHarvestedEvent(p, h.getLevel(), new BlockPos(1, 1, 1), Blocks.STONE.defaultBlockState(), ItemStack.EMPTY));
            blockStatus(h, p, "break_block", QuestStatus.ACTIVE);
            NeoForge.EVENT_BUS.post(new DepositHarvestedEvent(p, h.getLevel(), new BlockPos(1, 1, 1), Blocks.STONE.defaultBlockState(), ItemStack.EMPTY));
            Delivery.deliver(p, "test_rt_npc", "test_blocks/break_block");
            blockStatus(h, p, "break_block", QuestStatus.COMPLETED);

            acceptBlock(h, p, "place_block");
            h.getLevel().setBlock(new BlockPos(1, 1, 1), Blocks.OAK_PLANKS.defaultBlockState(), 3);
            var snapshot = net.neoforged.neoforge.common.util.BlockSnapshot.create(h.getLevel().dimension(), h.getLevel(), new BlockPos(1, 1, 1));
            var denied = new BlockEvent.EntityPlaceEvent(snapshot, Blocks.STONE.defaultBlockState(), p);
            denied.setCanceled(true);
            NeoForge.EVENT_BUS.post(denied);
            BlockPos second = new BlockPos(2, 1, 1);
            h.getLevel().setBlock(second, Blocks.STONE.defaultBlockState(), 3);
            var secondSnapshot = net.neoforged.neoforge.common.util.BlockSnapshot.create(h.getLevel().dimension(), h.getLevel(), second);
            NeoForge.EVENT_BUS.post(new BlockEvent.EntityMultiPlaceEvent(java.util.List.of(snapshot, secondSnapshot), Blocks.STONE.defaultBlockState(), p));
            Delivery.deliver(p, "test_rt_npc", "test_blocks/place_block");
            blockStatus(h, p, "place_block", QuestStatus.COMPLETED);
        } finally {
            p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_actions")
    public static void blockActionsRespectSequenceAndFakePlayers(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        var fake = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "block-machine"));
        try {
            acceptBlock(h, p, "sequence_break");
            NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(h.getLevel(), new BlockPos(1, 1, 1), Blocks.STONE.defaultBlockState(), p));
            NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(h.getLevel(), new BlockPos(1, 1, 1), Blocks.STONE.defaultBlockState(), fake));
            blockStatus(h, p, "sequence_break", QuestStatus.ACTIVE);
            QuestRuntime.trigger(p, ResourceLocation.parse("test_blocks:break_go"));
            NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(h.getLevel(), new BlockPos(1, 1, 1), Blocks.STONE.defaultBlockState(), fake));
            blockStatus(h, p, "sequence_break", QuestStatus.ACTIVE);
            NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(h.getLevel(), new BlockPos(1, 1, 1), Blocks.STONE.defaultBlockState(), p));
            Delivery.deliver(p, "test_rt_npc", "test_blocks/sequence_break");
            blockStatus(h, p, "sequence_break", QuestStatus.COMPLETED);
        } finally {
            p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }
}
