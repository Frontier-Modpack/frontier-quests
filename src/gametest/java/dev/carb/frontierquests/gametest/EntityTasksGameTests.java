package dev.carb.frontierquests.gametest;

import com.mojang.authlib.GameProfile;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.runtime.Delivery;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.runtime.EntityTasks;
import dev.carb.frontierquests.runtime.WorldActionTasks;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import dev.carb.frontierquests.api.quest.AcceptResult;

@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class EntityTasksGameTests {
    @GameTest(template = "empty", batch = "frontier_quests_entities")
    public static void entityAtFiltersTypeTagAndArea(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "entity-target"));
        var wrongType = EntityType.PIG.create(helper.getLevel());
        var unmarkedCow = EntityType.COW.create(helper.getLevel());
        var outsideCow = EntityType.COW.create(helper.getLevel());
        var markedCow = EntityType.COW.create(helper.getLevel());
        try {
            helper.getLevel().getChunk(0, 0);
            wrongType.setPos(2, 64, 2);
            helper.getLevel().addFreshEntity(wrongType);
            unmarkedCow.setPos(2, 64, 2);
            helper.getLevel().addFreshEntity(unmarkedCow);
            outsideCow.setPos(30, 64, 2);
            outsideCow.addTag("quest_target");
            helper.getLevel().addFreshEntity(outsideCow);
            helper.assertValueEqual(QuestStates.accept(player, "test_entities/cow"), AcceptResult.OK, "accept entity task");
            EntityTasks.tick(helper.getLevel().getServer(), List.of(player), 20);
            helper.assertValueEqual(QuestStates.status(player, "test_entities/cow"), QuestStatus.ACTIVE,
                    "wrong type, missing tag and matching entity outside the area do not count");

            markedCow.setPos(2, 64, 2);
            markedCow.addTag("quest_target");
            helper.getLevel().addFreshEntity(markedCow);
            EntityTasks.tick(helper.getLevel().getServer(), List.of(player), 40);
            Delivery.deliver(player, "test_rt_npc", "test_entities/cow");
            helper.assertValueEqual(QuestStates.status(player, "test_entities/cow"), QuestStatus.COMPLETED, "matching entity in area completes");
        } finally {
            wrongType.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            unmarkedCow.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            outsideCow.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            markedCow.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            player.server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_entities")
    public static void entityStateIsCheckedOnAcceptance(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "entity-accept"));
        var cow = EntityType.COW.create(helper.getLevel());
        try {
            helper.getLevel().getChunk(0, 0);
            cow.setPos(2, 64, 2);
            cow.addTag("accept_target");
            helper.getLevel().addFreshEntity(cow);
            helper.assertValueEqual(QuestStates.accept(player, "test_entities/acceptance"), AcceptResult.OK,
                    "accept matching entity task");
            Delivery.deliver(player, "test_rt_npc", "test_entities/acceptance");
            helper.assertValueEqual(QuestStates.status(player, "test_entities/acceptance"), QuestStatus.COMPLETED,
                    "entity state is checked as the quest becomes active");
        } finally {
            cow.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            player.server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_entities")
    public static void entityProgressCanFallAndDoesNotBypassDelivery(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "entity-delivery"));
        var cow = EntityType.COW.create(helper.getLevel());
        Quest quest = Quests.book().quest("test_entities/mixed_delivery");
        try {
            helper.getLevel().getChunk(0, 0);
            helper.assertValueEqual(QuestStates.accept(player, quest.id()), AcceptResult.OK, "accept mixed quest");
            cow.setPos(2, 64, 2);
            cow.addTag("mixed_target");
            helper.getLevel().addFreshEntity(cow);
            EntityTasks.tick(player.server, List.of(player), 20);
            UUID owner = player.getUUID();
            helper.assertValueEqual(QuestStates.progress(player.server, owner, quest, 0), 1L, "entity task is satisfied");
            helper.assertTrue(WorldActionTasks.checkmark(player, quest.id(), 1), "checkmark is recorded");
            helper.assertTrue(QuestStates.setProgress(player.server, owner, quest, 2, 1), "simulate the delivered requirement being ready");
            helper.assertTrue(QuestStates.setProgress(player.server, owner, quest, 0, 0), "reset the entity task for a state refresh");
            EntityTasks.tick(player.server, List.of(player), 40);
            helper.assertValueEqual(QuestStates.status(player, quest.id()), QuestStatus.ACTIVE,
                    "entity settling cannot complete a quest with delivery work");

            cow.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            EntityTasks.tick(player.server, List.of(player), 60);
            helper.assertValueEqual(QuestStates.progress(player.server, owner, quest, 0), 0L,
                    "the entity task falls back to zero when the cow disappears");
            helper.assertValueEqual(QuestStates.status(player, quest.id()), QuestStatus.ACTIVE,
                    "a mixed delivery quest remains active");
        } finally {
            cow.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            player.server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_entities")
    public static void entityTaskStaysDoneOnceTheSequenceMovedOn(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "entity-sequence"));
        var cow = EntityType.COW.create(helper.getLevel());
        Quest quest = Quests.book().quest("test_entities/sequence");
        UUID owner = player.getUUID();
        try {
            helper.getLevel().getChunk(0, 0);
            helper.assertValueEqual(QuestStates.accept(player, quest.id()), AcceptResult.OK, "accept the sequence");
            EntityTasks.tick(player.server, List.of(player), 20);
            helper.assertValueEqual(QuestStates.progress(player.server, owner, quest, 0), 0L, "nothing before the cow comes");
            cow.setPos(2, 64, 2);
            cow.addTag("sequence_target");
            helper.getLevel().addFreshEntity(cow);
            EntityTasks.tick(player.server, List.of(player), 40);
            helper.assertValueEqual(QuestStates.progress(player.server, owner, quest, 0), 1L, "the cow is there");

            cow.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            EntityTasks.tick(player.server, List.of(player), 60);
            helper.assertValueEqual(QuestStates.progress(player.server, owner, quest, 0), 1L,
                    "the cow left after the sequence went on: the task stays done");
            helper.assertValueEqual(EntityTasks.value(player, owner, quest, 0), 1L, "and it is not lowered by settling either");
            helper.assertTrue(WorldActionTasks.checkmark(player, quest.id(), 1), "the next task can be done");
            helper.assertValueEqual(QuestStates.status(player, quest.id()), QuestStatus.ACTIVE, "the last task is still open");
        } finally {
            cow.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            player.server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_entities", timeoutTicks = 400)
    public static void entityTaskUsesItsDimension(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "entity-dimension"));
        var overworldCow = EntityType.COW.create(helper.getLevel());
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        var netherCow = EntityType.COW.create(nether);
        Quest quest = Quests.book().quest("test_entities/nether");
        UUID owner = player.getUUID();
        BlockPos floorPos = new BlockPos(2, 63, 2);
        BlockPos cowFeetPos = new BlockPos(2, 64, 2);
        BlockPos cowHeadPos = new BlockPos(2, 65, 2);
        nether.setChunkForced(0, 0, true);
        // a chunk only ticks entities once the chunks around it are loaded too: in a fresh test world they have to
        // be generated, which on a slow machine outlasts the test; generate them now instead of while it waits
        for (int x = -2; x <= 2; x++)
            for (int z = -2; z <= 2; z++)
                nether.getChunk(x, z);
        BlockState oldFloor = nether.getBlockState(floorPos);
        BlockState oldFeet = nether.getBlockState(cowFeetPos);
        BlockState oldHead = nether.getBlockState(cowHeadPos);
        try {
            helper.getLevel().getChunk(0, 0);
            nether.setBlockAndUpdate(floorPos, Blocks.NETHERRACK.defaultBlockState());
            nether.setBlockAndUpdate(cowFeetPos, Blocks.AIR.defaultBlockState());
            nether.setBlockAndUpdate(cowHeadPos, Blocks.AIR.defaultBlockState());
            helper.assertValueEqual(QuestStates.accept(player, "test_entities/nether"), AcceptResult.OK, "accept nether task");
            overworldCow.setPos(2, 64, 2);
            overworldCow.addTag("nether_target");
            helper.assertTrue(helper.getLevel().addFreshEntity(overworldCow), "add matching cow in the other dimension");
            EntityTasks.tick(player.server, List.of(player), 20);
            helper.assertValueEqual(QuestStates.status(player, "test_entities/nether"), QuestStatus.ACTIVE,
                    "matching entity in another dimension does not count");
            netherCow.setPos(2, 64, 2);
            netherCow.addTag("nether_target");
            helper.assertTrue(nether.addFreshEntity(netherCow), "add matching cow in the configured dimension");
            helper.succeedWhen(() -> {
                nether.getChunkSource().tick(() -> true, true);
                boolean queryFound = nether.getEntities((net.minecraft.world.entity.Entity) null,
                        new AABB(0, 48, 0, 17, 81, 17), entity -> entity == netherCow).contains(netherCow);
                helper.assertTrue(queryFound, "Nether entity query pending: found=" + queryFound
                        + ", registered=" + (nether.getEntity(netherCow.getUUID()) == netherCow)
                        + ", added=" + netherCow.isAddedToLevel()
                        + ", removed=" + netherCow.isRemoved() + "/" + netherCow.getRemovalReason()
                        + ", chunk=" + nether.getChunkSource().hasChunk(0, 0)
                        + ", entityTicking=" + nether.isPositionEntityTicking(new BlockPos(2, 64, 2))
                        + ", level=" + (netherCow.level() == nether) + ", pos=" + netherCow.blockPosition());
                helper.assertValueEqual(EntityTasks.value(player, owner, quest, 0), 1L,
                        "state evaluation finds the Nether entity");
                EntityTasks.tick(player.server, List.of(player), 40);
                Delivery.deliver(player, "test_rt_npc", "test_entities/nether");
                helper.assertValueEqual(QuestStates.status(player, "test_entities/nether"), QuestStatus.COMPLETED,
                        "matching entity in the configured dimension counts");
                overworldCow.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                netherCow.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                nether.setBlockAndUpdate(floorPos, oldFloor);
                nether.setBlockAndUpdate(cowFeetPos, oldFeet);
                nether.setBlockAndUpdate(cowHeadPos, oldHead);
                nether.setChunkForced(0, 0, false);
                player.server.getPlayerList().remove(player);
            });
        } catch (RuntimeException | Error failure) {
            overworldCow.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            netherCow.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            nether.setBlockAndUpdate(floorPos, oldFloor);
            nether.setBlockAndUpdate(cowFeetPos, oldFeet);
            nether.setBlockAndUpdate(cowHeadPos, oldHead);
            nether.setChunkForced(0, 0, false);
            player.server.getPlayerList().remove(player);
            throw failure;
        }
    }

    @GameTest(template = "empty", batch = "frontier_quests_entities")
    public static void entityTaskWaitsForItsOwnPlayer(GameTestHelper helper) {
        ServerPlayer owner = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "entity-owner"));
        ServerPlayer other = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "entity-other"));
        var cow = EntityType.COW.create(helper.getLevel());
        try {
            helper.getLevel().getChunk(0, 0);
            helper.assertValueEqual(QuestStates.accept(owner, "test_entities/team"), AcceptResult.OK,
                    "the owner accepts the task");
            cow.setPos(2, 64, 2);
            cow.addTag("team_target");
            helper.assertTrue(helper.getLevel().addFreshEntity(cow), "add the entity after acceptance");
            EntityTasks.tick(owner.server, List.of(other), 20);
            helper.assertValueEqual(QuestStates.status(owner, "test_entities/team"), QuestStatus.ACTIVE,
                    "another player alone does not settle someone else's task");
            helper.assertValueEqual(QuestStates.progress(owner.server, owner.getUUID(),
                    Quests.book().quest("test_entities/team"), 0), 0L, "no progress without the owner");
            EntityTasks.tick(owner.server, List.of(owner), 40);
            Delivery.deliver(owner, "test_rt_npc", "test_entities/team");
            helper.assertValueEqual(QuestStates.status(owner, "test_entities/team"), QuestStatus.COMPLETED,
                    "the owner settles their entity task");
        } finally {
            cow.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            owner.server.getPlayerList().remove(owner);
            other.server.getPlayerList().remove(other);
        }
        helper.succeed();
    }
}
