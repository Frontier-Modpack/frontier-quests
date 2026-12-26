package dev.carb.frontierquests.gametest;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.JournalActions;
import dev.carb.frontierquests.api.event.QuestTaskCompletedEvent;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class JournalActionsGameTests {
    private static final ResourceLocation PROVIDER = FrontierQuests.id("test_journal_actions");
    private static final Map<UUID, Boolean> ENABLED = new HashMap<>();
    private static final Map<UUID, Integer> EXECUTIONS = new HashMap<>();
    private static final Map<UUID, Integer> TASK_EVENTS = new HashMap<>();

    static {
        JournalActions.register(PROVIDER, new JournalActions.Provider() {
            @Override
            public List<JournalActions.Action> actions(ServerPlayer player, Quest quest) {
                Boolean enabled = ENABLED.get(player.getUUID());
                return enabled == null ? List.of() : List.of(new JournalActions.Action(
                        "replay", Component.literal("Replay"), enabled, Component.empty()));
            }

            @Override
            public void execute(ServerPlayer player, Quest quest, String actionId) {
                EXECUTIONS.merge(player.getUUID(), 1, Integer::sum);
            }
        });
        NeoForge.EVENT_BUS.addListener(QuestTaskCompletedEvent.class, event -> {
            if (TASK_EVENTS.containsKey(event.getOwner()))
                TASK_EVENTS.merge(event.getOwner(), 1, Integer::sum);
        });
    }

    @GameTest(template = "empty")
    public static void actionsRecheckOwnershipAndCurrentAvailability(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        UUID owner = player.getUUID();
        Quest quest = Quests.book().quest("test_states/optional");
        ENABLED.put(owner, true);
        try {
            helper.assertTrue(JournalActions.actions(player, quest).isEmpty(), "untaken quest has no actions");
            helper.assertTrue(!JournalActions.execute(player, quest, PROVIDER, "replay"), "cannot forge ownership");
            QuestStates.give(player, quest.id());
            helper.assertTrue(JournalActions.actions(player, quest).get(PROVIDER).getFirst().enabled(), "active action shown");
            helper.assertTrue(!JournalActions.execute(player, quest, PROVIDER, "forged"), "unknown action denied");
            ENABLED.put(owner, false);
            helper.assertTrue(!JournalActions.execute(player, quest, PROVIDER, "replay"), "stale enabled action denied");
            ENABLED.put(owner, true);
            helper.assertTrue(JournalActions.execute(player, quest, PROVIDER, "replay"), "current enabled action executes");
            helper.assertValueEqual(EXECUTIONS.get(owner), 1, "only valid click reached provider");
            QuestStates.setProgress(player.server, owner, quest, 0, Long.MAX_VALUE);
            QuestStates.complete(player, quest.id());
            helper.assertTrue(JournalActions.execute(player, quest, PROVIDER, "replay"), "completed page can replay");
        } finally {
            ENABLED.remove(owner);
            EXECUTIONS.remove(owner);
            player.server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void taskEventOnlyFiresOnTargetTransition(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        UUID owner = player.getUUID();
        Quest quest = Quests.book().quest("test_states/optional");
        TASK_EVENTS.put(owner, 0);
        try {
            QuestStates.give(player, quest.id());
            long target = quest.tasks().getFirst().def().target();
            QuestStates.setProgress(player.server, owner, quest, 0, target - 1);
            helper.assertValueEqual(TASK_EVENTS.get(owner), 0, "partial progress has no completion event");
            QuestStates.setProgress(player.server, owner, quest, 0, target);
            QuestStates.addProgress(player.server, owner, quest, 0, 1);
            helper.assertValueEqual(TASK_EVENTS.get(owner), 1, "target transition fires once, clamped updates do not");
            QuestStates.setProgress(player.server, owner, quest, 0, target - 1);
            QuestStates.setProgress(player.server, owner, quest, 0, target);
            helper.assertValueEqual(TASK_EVENTS.get(owner), 2, "new below-target transition fires again");
        } finally {
            TASK_EVENTS.remove(owner);
            player.server.getPlayerList().remove(player);
        }
        helper.succeed();
    }
}
