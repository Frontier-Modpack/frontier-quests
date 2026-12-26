package dev.carb.frontierquests.gametest;

import com.mojang.authlib.GameProfile;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import dev.carb.frontierquests.api.quest.AcceptResult;

/**
 * Main quests left standing: the game days a quest has not moved, which the townsfolk complain
 * about ({@code staleQuestDays} in Frontier Core). Uses the quests of {@code test_states.json}.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public final class StaleQuestGameTests {
    private static final String P = "test_states/";

    private static Quest q(String id) {
        Quest quest = Quests.book().quest(P + id);
        if (quest == null)
            throw new GameTestAssertException("quest " + id + " did not load");
        return quest;
    }

    /** Just accepted: still; days later without progress: standing; a step of progress: back to none. */
    @GameTest(template = "empty")
    public static void idleDaysCountFromTheLastMove(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fq-stale"));
        var server = helper.getLevel().getServer();
        QuestStateGameTests.TestClock clock = new QuestStateGameTests.TestClock();
        clock.dayTicks = 10 * 24000L;
        QuestStates.setClock(clock);
        try {
            helper.assertValueEqual(QuestStates.idleDays(server, player.getUUID(), q("optional")), -1L, "not accepted");
            helper.assertValueEqual(QuestStates.accept(player, P + "optional"), AcceptResult.OK, "accept optional");
            helper.assertValueEqual(QuestStates.accept(player, P + "main_q"), AcceptResult.OK, "accept main");
            helper.assertValueEqual(QuestStates.idleDays(server, player.getUUID(), q("optional")), 0L, "just accepted");

            clock.dayTicks += 7 * 24000L;
            helper.assertValueEqual(QuestStates.idleDays(server, player.getUUID(), q("optional")), 7L, "seven days still");
            var main = FrontierQuestsApi.get().idleMainQuests(player);
            helper.assertValueEqual(main.get(q("main_q")), 7L, "the main quest stands too");
            helper.assertTrue(!main.containsKey(q("optional")), "an optional quest is not a main one");

            QuestStates.addProgress(server, player.getUUID(), q("optional"), 0, 1);
            helper.assertValueEqual(QuestStates.idleDays(server, player.getUUID(), q("optional")), 0L, "progress resets the count");
            clock.dayTicks += 2 * 24000L;
            helper.assertValueEqual(QuestStates.idleDays(server, player.getUUID(), q("optional")), 2L, "counts again from the move");

            clock.dayTicks = 0;                     // the clock set back: never negative
            helper.assertValueEqual(QuestStates.idleDays(server, player.getUUID(), q("optional")), 0L, "clock set back");
        } finally {
            QuestStates.setClock(QuestStates.WORLD_CLOCK);
        }
        helper.succeed();
    }
}
