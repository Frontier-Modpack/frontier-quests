package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.PooledDelivery;
import dev.carb.frontierquests.api.quest.ColonyMember;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.Colony;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Deliveries of together quests are shared by default, and a save written while they were personal
 * keeps what each player already handed over. In this package to write old personal progress straight into the states.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public final class PoolMigrationGameTests {
    private static final String MIGRATE = "test_pooled/migrate";

    @GameTest(template = "empty")
    public static void togetherDeliveriesPooledByDefault(GameTestHelper h) {
        Quest shared = Quests.book().quest("test_pooled/defaults");
        h.assertTrue(PooledDelivery.is(shared, 0), "a together delivery is pooled without saying so");
        h.assertValueEqual(shared.tasks().get(0).perColonist(), 0.5, "half again per extra colonist by default");
        h.assertTrue(PooledDelivery.is(shared, 1), "a single item is pooled too");
        h.assertValueEqual(shared.tasks().get(1).perColonist(), 0.0, "a single item is never multiplied");
        h.assertFalse(PooledDelivery.is(shared, 2), "\"pooled\": false keeps a task personal");
        h.assertValueEqual(shared.tasks().get(3).perColonist(), 0.0, "an explicit per_colonist wins");
        h.assertFalse(PooledDelivery.is(Quests.book().quest("test_pooled/alone"), 0), "a personal quest stays personal");
        h.assertValueEqual(PooledDelivery.scaled(16, 0.5, 2), 24L, "two colonists: 16 becomes 24");
        h.assertValueEqual(PooledDelivery.scaled(16, 0.5, 3), 32L, "three colonists: 16 becomes 32");
        h.assertFalse(Quests.book().report().issues().stream().anyMatch(issue -> issue.toString().contains("test_pooled/")
                        // whether the test giver was registered before the book loaded is not about deliveries
                        && !issue.toString().contains("unknown giver")),
                "the defaults raise no validation issue");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_pooled")
    public static void personalProgressImportedOnce(GameTestHelper h) {
        var server = h.getLevel().getServer();
        for (ServerPlayer left : List.copyOf(server.getPlayerList().getPlayers())) server.getPlayerList().remove(left);
        for (ColonyMember member : Colony.members(server)) if (!member.online()) Colony.remove(server, member.id());
        var a = h.makeMockServerPlayerInLevel();
        var b = h.makeMockServerPlayerInLevel();
        Quest quest = Quests.book().quest(MIGRATE);
        QuestProgress data = QuestProgress.get(server);
        data.pools().remove(MIGRATE);
        try {
            QuestStates.give(a, MIGRATE);
            QuestStates.give(b, MIGRATE);
            // an old save: no pool yet, each player delivered on his own
            data.pools().remove(MIGRATE);
            data.state(a.getUUID(), MIGRATE).setProgress(0, 2);
            data.state(b.getUUID(), MIGRATE).setProgress(0, 3);
            data.state(b.getUUID(), MIGRATE).setProgress(1, 2);
            PooledDelivery.restore(server);
            PoolState pool = data.pools().get(MIGRATE);
            h.assertValueEqual(pool.targets.get(0), 6L, "target scaled for the two colonists");
            h.assertValueEqual(pool.totals.get(0), 5L, "both personal deliveries counted");
            h.assertValueEqual(pool.totals.get(1), 2L, "second task imported as well");
            h.assertValueEqual(pool.contributions.get(b.getUUID()), 5L, "contributions follow what each handed over");
            h.assertValueEqual(QuestStates.progress(server, a.getUUID(), quest, 0), 5L, "the shared total is mirrored to each player");

            PooledDelivery.restore(server);
            h.assertValueEqual(pool.totals.get(0), 5L, "a second load imports nothing again");

            // a pool saved before the second task was pooled, read with a third colonist about: only the new task is
            // imported and sized for three, the saved target stays the one fixed for two
            var c = h.makeMockServerPlayerInLevel();
            pool.targets.remove(1);
            pool.totals.remove(1);
            data.state(a.getUUID(), MIGRATE).setProgress(1, 1);
            data.state(b.getUUID(), MIGRATE).setProgress(1, 0);
            PooledDelivery.restore(server);
            h.assertValueEqual(pool.targets.get(0), 6L, "a saved target is never computed again");
            h.assertValueEqual(pool.targets.get(1), 4L, "the task that became pooled is sized now");
            h.assertValueEqual(pool.totals.get(1), 1L, "and imports the personal progress");
            server.getPlayerList().remove(c);
            Colony.remove(server, c.getUUID());

            ItemStack wheat = new ItemStack(Items.WHEAT, 4);
            h.assertValueEqual(PooledDelivery.deliver(a, MIGRATE, 0, wheat, 4), 1, "only what is still missing is taken");
            h.assertValueEqual(wheat.getCount(), 3, "the rest stays in hand");
            PooledDelivery.deliver(b, MIGRATE, 1, new ItemStack(Items.BREAD, 4), 4);
            h.assertValueEqual(QuestStates.status(a, quest), QuestStatus.ACTIVE, "a full pool waits for the giver");
            for (ServerPlayer player : List.of(a, b)) {
                dev.carb.frontierquests.api.FrontierQuestsApi.get().deliver(player, "test_rt_npc", MIGRATE);
                h.assertValueEqual(QuestStates.status(player, quest), QuestStatus.COMPLETED, "each one closes it at the giver");
            }
        } finally {
            for (ServerPlayer player : List.of(a, b)) {
                QuestStates.reset(server, player.getUUID(), MIGRATE);
                server.getPlayerList().remove(player);
                Colony.remove(server, player.getUUID());
            }
            data.pools().remove(MIGRATE);
            data.setDirty();
        }
        h.succeed();
    }
}
