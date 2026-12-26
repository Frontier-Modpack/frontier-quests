package dev.carb.frontierquests.gametest;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.find.DropClaims;
import dev.carb.frontierquests.find.QuestDropEntity;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.QuestRuntime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class FindGameTests {
    private static LivingDropsEvent drops(GameTestHelper h, ServerPlayer player, EntityType<? extends net.minecraft.world.entity.LivingEntity> type) {
        var mob = type.create(h.getLevel());
        mob.setPos(h.absoluteVec(new Vec3(1, 2, 1)));
        var event = new LivingDropsEvent(mob, player.damageSources().playerAttack(player), new ArrayList<>(), true);
        NeoForge.EVENT_BUS.post(event);
        dev.carb.frontierquests.find.QuestFinds.flush(player.server);
        return event;
    }

    private static List<QuestDropEntity> found(GameTestHelper h, UUID owner, String id) {
        return h.getLevel().getEntitiesOfClass(QuestDropEntity.class,
                h.getBounds().inflate(4), e -> e.questId().equals("test_finds/" + id) && e.owner().filter(owner::equals).isPresent());
    }

    @GameTest(template = "empty", batch = "frontier_quests_finds")
    public static void questItemsDropOnlyWhileNeeded(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            h.assertTrue(drops(h, p, EntityType.COW).getDrops().isEmpty(), "wrong mob without active quest");
            QuestStates.accept(p, "test_finds/items");
            h.assertTrue(drops(h, p, EntityType.COW).getDrops().isEmpty(), "wrong mob");
            var event = drops(h, p, EntityType.ZOMBIE);
            h.assertValueEqual(event.getDrops().size(), 1, "one quest-item drop");
            ItemStack stack = event.getDrops().iterator().next().getItem();
            h.assertTrue(stack.is(Items.APPLE) && stack.getCount() == 2, "configured item and quantity");
            var quest = Quests.book().quest("test_finds/items");
            QuestStates.setProgress(p.server, p.getUUID(), quest, 0, 2);
            h.assertValueEqual(QuestStates.status(p, quest.id()), QuestStatus.ACTIVE, "another task keeps quest active");
            h.assertTrue(drops(h, p, EntityType.ZOMBIE).getDrops().isEmpty(), "drop stops when its item task is done");
        } finally { p.server.getPlayerList().remove(p); }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_finds")
    public static void foundQuestIsReservedForTheKillerAndGivenOnceOnClick(GameTestHelper h) {
        ServerPlayer a = h.makeMockServerPlayerInLevel();
        ServerPlayer other = h.makeMockServerPlayerInLevel();
        try {
            drops(h, a, EntityType.ZOMBIE);
            drops(h, a, EntityType.ZOMBIE);
            h.assertValueEqual(found(h, a.getUUID(), "found").size(), 1, "duplicate deaths leave only one invitation");
            h.assertTrue(found(h, a.getUUID(), "never").isEmpty(), "zero chance");
            var entity = found(h, a.getUUID(), "found").getFirst();
            h.assertValueEqual(QuestStates.status(a, entity.questId()), QuestStatus.LOCKED, "not accepted until clicked");
            entity.interact(other, InteractionHand.MAIN_HAND);
            h.assertFalse(entity.isRemoved(), "another player cannot take it");
            entity.interact(a, InteractionHand.MAIN_HAND);
            h.assertTrue(entity.isRemoved(), "right click removes the invitation");
            h.assertValueEqual(QuestStates.status(a, "test_finds/found"), QuestStatus.ACTIVE, "accepted by the killer");
            h.assertTrue(QuestStates.hasReceived(a, Quests.book().quest("test_finds/found")), "once-only flag");
            drops(h, a, EntityType.ZOMBIE);
            h.assertTrue(found(h, a.getUUID(), "found").isEmpty(), "received quest does not drop again");
        } finally {
            for (ServerPlayer p : List.of(a, other)) p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_finds")
    public static void reservationsPersistAndExpire(GameTestHelper h) {
        DropClaims claims = new DropClaims();
        UUID owner = UUID.randomUUID(), entity = UUID.randomUUID();
        h.assertTrue(claims.reserve(owner, "a/quest", entity, 100), "first reservation");
        var loaded = DropClaims.load(claims.save(new CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertFalse(loaded.reserve(owner, "a/quest", UUID.randomUUID(), 101), "saved reservation prevents duplicate after restart");
        loaded.release(owner, "a/quest", UUID.randomUUID());
        h.assertFalse(loaded.reserve(owner, "a/quest", UUID.randomUUID(), 102), "another entity cannot release reservation");
        h.assertTrue(loaded.reserve(owner, "a/quest", UUID.randomUUID(), 100 + DropClaims.LIFETIME), "five minutes allow another drop");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_finds")
    public static void invitationSurvivesDamageAndSavesOwnership(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            drops(h, p, EntityType.ZOMBIE);
            var entity = found(h, p.getUUID(), "found").getFirst();
            h.assertFalse(entity.hurt(p.damageSources().lava(), 100), "lava cannot destroy invitation");
            h.assertFalse((net.minecraft.world.entity.Entity) entity instanceof ItemEntity, "hoppers and walking pickup cannot collect it");
            CompoundTag saved = new CompoundTag();
            entity.saveWithoutId(saved);
            var restored = dev.carb.frontierquests.registry.QuestEntities.QUEST_DROP.get().create(h.getLevel());
            restored.load(saved);
            h.assertTrue(restored.belongsTo(p) && restored.questId().equals(entity.questId()), "owner and quest survive save");
            saved.putLong("expires", h.getLevel().getServer().overworld().getGameTime());
            restored.load(saved);
            restored.tick();
            h.assertTrue(restored.isRemoved(), "expired invitation despawns");
            entity.discard();
        } finally { p.server.getPlayerList().remove(p); }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_finds")
    public static void locationAndInventoryStartsGiveOnce(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            p.setPos(1234.5, 64, 1234.5);
            p.getInventory().setItem(0, new ItemStack(Items.DIAMOND));
            QuestRuntime.tick(p.server, List.of(p), 10);
            h.assertValueEqual(QuestStates.status(p, "test_finds/location"), QuestStatus.ACTIVE, "location start");
            h.assertValueEqual(QuestStates.status(p, "test_finds/item_start"), QuestStatus.ACTIVE, "inventory start");
            QuestStates.complete(p, "test_finds/location");
            QuestRuntime.tick(p.server, List.of(p), 20);
            h.assertValueEqual(QuestStates.status(p, "test_finds/location"), QuestStatus.COMPLETED, "start is once-only");
        } finally { p.server.getPlayerList().remove(p); }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_finds")
    public static void inventoryStartWaitsForPrerequisiteWithoutReacquiringMaterial(GameTestHelper h) {
        ServerPlayer first = h.makeMockServerPlayerInLevel();
        ServerPlayer other = h.makeMockServerPlayerInLevel();
        String id = "test_finds/item_after_prerequisite";
        try {
            first.getInventory().clearContent();
            other.getInventory().clearContent();
            first.getInventory().setItem(0, new ItemStack(Items.EMERALD));
            QuestRuntime.tick(first.server, List.of(first, other), 10);
            h.assertValueEqual(QuestStates.status(first, id), QuestStatus.LOCKED, "material alone does not bypass the prerequisite");
            QuestStates.complete(first, "test_finds/craft_sequence");
            QuestStates.complete(other, "test_finds/craft_sequence");
            QuestRuntime.tick(first.server, List.of(first, other), 20);
            h.assertValueEqual(QuestStates.status(first, id), QuestStatus.ACTIVE, "already carried material starts the quest when the prerequisite completes");
            h.assertValueEqual(QuestStates.status(other, id), QuestStatus.LOCKED, "another player's material does not start the quest");
            other.getInventory().setItem(0, new ItemStack(Items.GOLD_INGOT));
            QuestRuntime.tick(first.server, List.of(first, other), 30);
            h.assertValueEqual(QuestStates.status(other, id), QuestStatus.ACTIVE, "either material starts the quest after the prerequisite");
            first.getInventory().clearContent();
            QuestRuntime.tick(first.server, List.of(first), 40);
            h.assertValueEqual(QuestStates.status(first, id), QuestStatus.ACTIVE, "the active quest survives removal of the starting material");
            QuestStates.complete(first, id);
            first.getInventory().setItem(0, new ItemStack(Items.GOLD_INGOT));
            QuestRuntime.tick(first.server, List.of(first), 50);
            h.assertValueEqual(QuestStates.status(first, id), QuestStatus.COMPLETED, "acquiring another alternative never gives the quest twice");
        } finally {
            for (ServerPlayer p : List.of(first, other)) p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_finds")
    public static void oneCraftDoesNotAdvanceTwoSequentialEventTasks(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            QuestStates.accept(p, "test_finds/craft_sequence");
            var grid = new net.minecraft.world.inventory.TransientCraftingContainer(p.inventoryMenu, 2, 2);
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemCraftedEvent(p,
                    new ItemStack(Items.STICK, 8), grid));
            h.assertValueEqual(QuestStates.status(p, "test_finds/craft_sequence"), QuestStatus.ACTIVE, "one craft advances only current task");
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemCraftedEvent(p,
                    new ItemStack(Items.STICK, 4), grid));
            h.assertValueEqual(QuestStates.status(p, "test_finds/craft_sequence"), QuestStatus.ACTIVE, "crafting finishes work but waits for the giver");
            dev.carb.frontierquests.runtime.Delivery.deliver(p, "test_rt_npc", "test_finds/craft_sequence");
            h.assertValueEqual(QuestStates.status(p, "test_finds/craft_sequence"), QuestStatus.COMPLETED, "reporting completes the quest");
        } finally { p.server.getPlayerList().remove(p); }
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_finds")
    public static void lateDropCancellationPreventsInvitations(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        try {
            var zombie = EntityType.ZOMBIE.create(h.getLevel());
            zombie.setPos(h.absoluteVec(new Vec3(1, 2, 1)));
            var event = new LivingDropsEvent(zombie, p.damageSources().playerAttack(p), new ArrayList<>(), true);
            NeoForge.EVENT_BUS.post(event);
            event.setCanceled(true); // a later subscriber can cancel after the quest listener ran
            dev.carb.frontierquests.find.QuestFinds.flush(p.server);
            h.assertTrue(found(h, p.getUUID(), "found").isEmpty(), "final cancellation prevents world side effects");
        } finally { p.server.getPlayerList().remove(p); }
        h.succeed();
    }
}
