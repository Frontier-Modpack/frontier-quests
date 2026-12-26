package dev.carb.frontierquests.gametest;

import com.mojang.authlib.GameProfile;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import dev.carb.frontierquests.api.event.QuestCompletedEvent;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The paths the other tests drive by hand, through the real thing: the login event and a datapack reload.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class IntegrationGameTests {
    private static final List<QuestCompletedEvent> COMPLETED = new CopyOnWriteArrayList<>();

    static {
        NeoForge.EVENT_BUS.addListener(QuestCompletedEvent.class, COMPLETED::add);
    }

    /** A mock player that really joins the server (placeNewPlayer posts the login event), with a channel the server can send to. */
    private static ServerPlayer login(GameTestHelper helper, String name) {
        return helper.makeMockServerPlayerInLevel();
    }

    private static void logout(ServerPlayer... players) {
        for (ServerPlayer p : players)
            p.server.getPlayerList().remove(p);
    }

    /** End of the Line comes with the first real login, once. */
    @GameTest(template = "empty", batch = "frontier_quests_integration")
    public static void loginEventGivesJoinQuest(GameTestHelper helper) {
        ServerPlayer p = login(helper, "login");
        helper.assertValueEqual(QuestStates.status(p, "test_runtime/eotl"), QuestStatus.LOCKED, "nothing at once: the starting quests wait");
        dev.carb.frontierquests.runtime.QuestRuntime.welcomeNow(p);
        helper.assertValueEqual(QuestStates.status(p, "test_runtime/eotl"), QuestStatus.ACTIVE, "eotl after login");
        FrontierQuestsApi.get().trigger(p, "test_rt:eotl_done");
        helper.assertValueEqual(QuestStates.status(p, "test_runtime/eotl"), QuestStatus.COMPLETED, "eotl done");
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(p));
        helper.assertValueEqual(QuestStates.status(p, "test_runtime/eotl"), QuestStatus.COMPLETED, "not given again");
        logout(p);
        helper.succeed();
    }

    /** A real /reload swaps the book, and the active-task index is rebuilt on it. */
    @GameTest(template = "empty", batch = "frontier_quests_reload", timeoutTicks = 400)
    public static void datapackReload(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        ServerPlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "it-reload"));
        QuestStates.give(p, "test_runtime/eotl", true);
        QuestBook before = Quests.book();
        CompletableFuture<Void> reload = server.reloadResources(server.getPackRepository().getSelectedIds());
        helper.succeedWhen(() -> {
            helper.assertTrue(reload.isDone(), "reload finished");
            helper.assertFalse(reload.isCompletedExceptionally(), "reload ok");
            helper.assertTrue(Quests.book() != before, "new book");
            helper.assertTrue(Quests.book().quest("test_runtime/eotl") != null, "quests loaded again");
            FrontierQuestsApi.get().trigger(p, "test_rt:eotl_done");
            helper.assertValueEqual(QuestStates.status(p, "test_runtime/eotl"), QuestStatus.COMPLETED, "task still indexed after reload");
        });
    }
}
