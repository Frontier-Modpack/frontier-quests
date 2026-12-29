package dev.carb.frontierquests.gametest;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.runtime.Colony;
import dev.carb.frontierquests.api.quest.QuestStatus;
import java.util.List;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.ColonyMember;

/** A shared quest ({@code together}) goes ahead only once every active member has taken it. */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class TogetherGameTests {
    private static final String Q = "test_runtime/together_q";
    private static final ResourceLocation GO = ResourceLocation.parse("test_rt:together");

    @BeforeBatch(batch = "frontier_quests_together")
    public static void nobodyElse(ServerLevel level) {
        emptyColony(level);
    }

    /**
     * Takes off the server and the roster everybody an earlier batch left behind, online or not: they would count as
     * members. Batches run one after the other, so nobody else needs them.
     */
    static void emptyColony(ServerLevel level) {
        var server = level.getServer();
        for (ServerPlayer left : List.copyOf(server.getPlayerList().getPlayers()))
            server.getPlayerList().remove(left);
        for (ColonyMember member : Colony.members(server))
            Colony.remove(server, member.id());
    }

    /** Its own batch: the mock players of other tests online would be on board or not, and hold this one back. */
    @GameTest(template = "empty", batch = "frontier_quests_together")
    public static void waitsForEverybodyOnline(GameTestHelper helper) {
        ServerPlayer a = helper.makeMockServerPlayerInLevel();
        ServerPlayer b = helper.makeMockServerPlayerInLevel();
        FrontierQuestsApi api = FrontierQuestsApi.get();
        forgetOthers(helper);
        try {
            helper.assertValueEqual(QuestStates.accept(a, Q), AcceptResult.OK, "a takes it");
            helper.assertTrue(!api.everybodyOnBoard(a.server, GO), "b has not taken it");
            api.trigger(a, GO);
            helper.assertValueEqual(QuestStates.status(a, Q), QuestStatus.ACTIVE, "done, but it waits for b");
            helper.assertValueEqual(QuestStates.accept(b, Q), AcceptResult.OK, "b takes it");
            helper.assertTrue(api.everybodyOnBoard(a.server, GO), "everybody on board");
            helper.assertValueEqual(QuestStates.status(a, Q), QuestStatus.ACTIVE, "ready work still waits for its giver");
            api.deliver(a, "test_rt_npc", Q);
            helper.assertValueEqual(QuestStates.status(a, Q), QuestStatus.COMPLETED, "hand-in closes once everybody is on board");
            helper.assertTrue(api.everybodyOnBoard(a.server, ResourceLocation.parse("test_rt:nobody_waits")),
                    "a trigger no together quest waits for never holds back");
        } finally {
            a.server.getPlayerList().remove(a);
            b.server.getPlayerList().remove(b);
        }
        helper.succeed();
    }

    /** A member who logged out still holds the quest back, until they are removed from the roster. */
    @GameTest(template = "empty", batch = "frontier_quests_together")
    public static void offlineMemberBlocksUntilRemoved(GameTestHelper helper) {
        ServerPlayer a = helper.makeMockServerPlayerInLevel();
        ServerPlayer b = helper.makeMockServerPlayerInLevel();
        FrontierQuestsApi api = FrontierQuestsApi.get();
        String name = b.getUUID().toString(); // every mock player has the same name
        forgetOthers(helper);
        try {
            Colony.onLogin(a);
            Colony.onLogin(b);
            helper.assertValueEqual(QuestStates.accept(a, Q), AcceptResult.OK, "a takes it");
            b.server.getPlayerList().remove(b);
            Colony.onLogout(b);
            helper.assertTrue(!api.everybodyOnBoard(a.server, GO), "b is offline but still a member");
            helper.assertTrue(api.removeColonyMember(a.server, name), "b is removed");
            helper.assertTrue(api.everybodyOnBoard(a.server, GO), "a removed member holds nobody back");
        } finally {
            a.server.getPlayerList().remove(a);
        }
        helper.succeed();
    }

    /** A together quest opens for everybody once one player meets its requirements; a personal quest does not. */
    @GameTest(template = "empty", batch = "frontier_quests_together")
    public static void townProgressOpensTogetherQuestsForEverybody(GameTestHelper helper) {
        ServerPlayer a = helper.makeMockServerPlayerInLevel();
        ServerPlayer b = helper.makeMockServerPlayerInLevel();
        FrontierQuestsApi api = FrontierQuestsApi.get();
        forgetOthers(helper);
        try {
            helper.assertValueEqual(QuestStates.accept(a, "test_runtime/town_step"), AcceptResult.OK, "a takes the step");
            api.trigger(a, ResourceLocation.parse("test_rt:town_step"));
            api.deliver(a, "test_rt_npc", "test_runtime/town_step");
            helper.assertValueEqual(QuestStates.status(a, "test_runtime/town_step"), QuestStatus.COMPLETED, "a has done the step");
            helper.assertValueEqual(QuestStates.status(b, "test_runtime/town_world"), QuestStatus.OFFERED,
                    "the town quest is open for b too");
            helper.assertValueEqual(QuestStates.status(b, "test_runtime/town_personal"), QuestStatus.LOCKED,
                    "a personal quest still waits for b's own step");
        } finally {
            a.server.getPlayerList().remove(a);
            b.server.getPlayerList().remove(b);
        }
        helper.succeed();
    }

    /** The mock players of earlier tests stay on the roster, offline and seen just now: they would hold these back. */
    private static void forgetOthers(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (ColonyMember member : Colony.members(server))
            if (!member.online())
                Colony.remove(server, member.id());
    }
}
