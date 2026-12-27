package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.quest.AbandonResult;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.task.DeliverTask;
import dev.carb.frontierquests.api.task.ItemTask;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.Quests;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The toast of a task just done: once per run, never for a task already done at acceptance or one that closes the quest. */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class TaskNoticeGameTests {
    private static final String Q = "test_runtime/gives_q";

    @GameTest(template = "empty", batch = "frontier_quests_task_notice")
    public static void aTaskDoneIsToldOnce(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        try {
            Quest quest = Quests.book().quest(Q);
            TaskNotices.flush(player.server);
            helper.assertValueEqual(QuestStates.accept(player, Q), AcceptResult.OK, "taken");
            set(player, quest, 0, 1);
            helper.assertValueEqual(told(player), List.of(), "done in the tick it is taken: nothing");
            set(player, quest, 0, 0);
            set(player, quest, 0, 1);
            helper.assertValueEqual(told(player), List.of(0), "a task done is told");
            set(player, quest, 0, 0);
            set(player, quest, 0, 1);
            helper.assertValueEqual(told(player), List.of(), "down and up again: not told twice");
            set(player, quest, 1, 1);
            helper.assertTrue(Settling.settle(player, player.getUUID(), quest, true), "handed in to its giver: the quest closes");
            helper.assertValueEqual(told(player), List.of(), "the quest's own toast is enough");
        } finally {
            player.server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_task_notice")
    public static void aNewRunTellsAgain(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        try {
            Quest quest = Quests.book().quest(Q);
            for (int run = 1; run <= 2; run++) {
                helper.assertValueEqual(QuestStates.accept(player, Q), AcceptResult.OK, "taken, run " + run);
                TaskNotices.flush(player.server);
                set(player, quest, 0, 1);
                helper.assertValueEqual(told(player), List.of(0), "told in run " + run);
                helper.assertValueEqual(QuestStates.abandon(player, Q), AbandonResult.OK, "abandoned, run " + run);
            }
        } finally {
            player.server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    /** Having the items, or handing them over, is told by the list and by the giver. */
    @GameTest(template = "empty", batch = "frontier_quests_task_notice")
    public static void itemsAreNotTold(GameTestHelper helper) {
        int seen = 0;
        for (Quest quest : Quests.book().quests())
            for (var task : quest.tasks())
                if (task.def() instanceof ItemTask || task.def() instanceof DeliverTask) {
                    seen++;
                    helper.assertFalse(task.def().announced(), quest.id() + " would tell about items");
                }
        helper.assertTrue(seen > 0, "some test quest asks for items");
        helper.succeed();
    }

    private static void set(ServerPlayer player, Quest quest, int task, int value) {
        QuestStates.setProgress(player.server, player.getUUID(), quest, task, value);
    }

    /** The tasks of this player announced by a flush. */
    private static List<Integer> told(ServerPlayer player) {
        return TaskNotices.flush(player.server).stream().filter(done -> done.player().equals(player.getUUID()))
                .map(TaskNotices.Done::task).toList();
    }
}
