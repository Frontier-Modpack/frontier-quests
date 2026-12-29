package dev.carb.frontierquests.gametest;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import dev.carb.frontierquests.api.quest.GiveResult;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import java.util.function.Consumer;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The quests of the guide come one at a time. Quests in guide.json and test_guide_keys.json. */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class GuideQueueGameTests {
    private static final String FIRST = "guide/test_first", SECOND = "guide/test_second", MOMENT = "guide/test_moment",
            GATED = "guide/test_gated", OPEN = "test_guide_keys/open", LATE = "test_guide_keys/late";
    private static final ResourceLocation MOMENT_COMES = ResourceLocation.parse("test_rt:guide_moment"),
            GATED_COMES = ResourceLocation.parse("test_rt:guide_gated"),
            FOUND = ResourceLocation.parse("test_rt:guide_found");

    @GameTest(template = "empty")
    public static void heldWhileUnreadAndReleasedInFileOrder(GameTestHelper h) {
        player(h, p -> {
            QuestStates.give(p, OPEN);
            h.assertValueEqual(QuestStates.status(p, FIRST), QuestStatus.ACTIVE, "the first due page starts");
            h.assertTrue(QuestStates.status(p, SECOND) != QuestStatus.ACTIVE, "the second waits for it to be read");
            QuestStates.complete(p, FIRST);
            h.assertValueEqual(QuestStates.status(p, SECOND), QuestStatus.ACTIVE, "and starts at once");
        });
    }

    @GameTest(template = "empty")
    public static void aMomentIsKeptUntilItsTurn(GameTestHelper h) {
        player(h, p -> {
            QuestStates.give(p, OPEN);
            FrontierQuestsApi.get().trigger(p, MOMENT_COMES);
            h.assertTrue(QuestStates.status(p, MOMENT) != QuestStatus.ACTIVE, "held while a page is unread");
            QuestStates.complete(p, FIRST);
            h.assertValueEqual(QuestStates.status(p, SECOND), QuestStatus.ACTIVE, "the file's order comes first");
            h.assertTrue(QuestStates.status(p, MOMENT) != QuestStatus.ACTIVE, "still held");
            QuestStates.complete(p, SECOND);
            h.assertValueEqual(QuestStates.status(p, MOMENT), QuestStatus.ACTIVE, "started later, the moment long gone");
            h.assertTrue(!due(p, MOMENT), "and no longer kept");
        });
    }

    @GameTest(template = "empty")
    public static void aKeptMomentIsSaved(GameTestHelper h) {
        player(h, p -> {
            FrontierQuestsApi.get().trigger(p, GATED_COMES);
            h.assertTrue(QuestStates.status(p, GATED) != QuestStatus.ACTIVE, "its requirement is missing");
            var registries = h.getLevel().registryAccess();
            var saved = QuestProgress.get(p.server).save(new CompoundTag(), registries);
            var loaded = QuestProgress.load(saved, registries).owner(p.getUUID());
            h.assertTrue(loaded != null && loaded.dueGuides().contains(GATED), "kept through save and load");
            QuestStates.complete(p, LATE);
            h.assertValueEqual(QuestStates.status(p, GATED), QuestStatus.ACTIVE, "it starts once the requirement is done");
        });
    }

    @GameTest(template = "empty")
    public static void otherLinesAndGivenQuestsAreNotLimited(GameTestHelper h) {
        player(h, p -> {
            QuestStates.give(p, OPEN);
            FrontierQuestsApi.get().trigger(p, FOUND);
            h.assertValueEqual(QuestStates.status(p, "test_guide_keys/found_one"), QuestStatus.ACTIVE, "found one");
            h.assertValueEqual(QuestStates.status(p, "test_guide_keys/found_two"), QuestStatus.ACTIVE, "and the other");
            h.assertValueEqual(QuestStates.give(p, MOMENT), GiveResult.OK, "a command or the API is not held");
            h.assertValueEqual(QuestStates.status(p, MOMENT), QuestStatus.ACTIVE, "two pages, given by hand");
            QuestStates.complete(p, FIRST);
            h.assertTrue(QuestStates.status(p, SECOND) != QuestStatus.ACTIVE, "the next waits for all of them");
            QuestStates.complete(p, MOMENT);
            h.assertValueEqual(QuestStates.status(p, SECOND), QuestStatus.ACTIVE, "then it starts");
        });
    }

    private static boolean due(ServerPlayer player, String quest) {
        var data = QuestProgress.get(player.server).owner(player.getUUID());
        return data != null && data.dueGuides().contains(quest);
    }

    private static void player(GameTestHelper h, Consumer<ServerPlayer> test) {
        ServerPlayer player = h.makeMockServerPlayerInLevel();
        try {
            test.accept(player);
        } finally {
            player.server.getPlayerList().remove(player);
        }
        h.succeed();
    }
}
