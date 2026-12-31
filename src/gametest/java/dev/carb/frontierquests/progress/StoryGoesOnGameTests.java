package dev.carb.frontierquests.progress;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.ChapterCardHold;
import dev.carb.frontierquests.api.event.ChapterOpenedEvent;
import dev.carb.frontierquests.api.event.QuestOfferedEvent;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Mission;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.net.ChapterNotices;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.story.Stories;
import dev.carb.frontierquests.story.StoryLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A story that stops at a chapter and goes on in a later version of the pack: what who closed the last chapter is told
 * then, and what he gets when the next one is there. Over the quests test_gate_grow/, in a batch of its own.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class StoryGoesOnGameTests {
    private static final String BATCH = "frontier_quests_story_goes_on", W = "test_gate_grow/";

    private static final List<ChapterOpenedEvent> CHAPTERS = new CopyOnWriteArrayList<>();
    private static final List<QuestOfferedEvent> OFFERED = new CopyOnWriteArrayList<>();
    private static final Set<UUID> BUSY = ConcurrentHashMap.newKeySet();
    private static final AtomicBoolean LISTENING = new AtomicBoolean();

    private static Chapter chapter(String id, List<String> opens, String goal) {
        return new Chapter(id, id, opens, List.of(new Mission(id + "_m", id, List.of(goal), List.of())));
    }

    private static final List<Chapter> WRITTEN = List.of(
            chapter("on_a", List.of("test_gate_grow_npc"), W + "one"), chapter("on_b", List.of(), W + "three"));
    /** The story as it stands, with more to come, and the same one with two chapters more. */
    private static final Story SHORT = new Story(true, true, WRITTEN);
    private static final Story LONGER = new Story(true, List.of(WRITTEN.get(0), WRITTEN.get(1),
            chapter("on_c", List.of(), W + "five"), chapter("on_d", List.of(), W + "four")));

    @BeforeBatch(batch = BATCH)
    public static void setStory(ServerLevel level) {
        if (LISTENING.compareAndSet(false, true)) {
            NeoForge.EVENT_BUS.addListener(ChapterOpenedEvent.class, CHAPTERS::add);
            NeoForge.EVENT_BUS.addListener(QuestOfferedEvent.class, OFFERED::add);
            ChapterCardHold.holdWhile(player -> BUSY.contains(player.getUUID()));
        }
        Stories.set(SHORT);
    }

    @AfterBatch(batch = BATCH)
    public static void dropStory(ServerLevel level) {
        Stories.set(Story.EMPTY);
        BUSY.clear();
    }

    private static ServerPlayer offline(GameTestHelper helper) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fq-goes-on"));
    }

    private static void done(GameTestHelper helper, ServerPlayer player, String quest) {
        helper.assertValueEqual(QuestStates.accept(player, W + quest), AcceptResult.OK, "takes " + quest);
        QuestStates.complete(player, W + quest);
    }

    /** What a login or a /reload does. */
    private static void login(ServerPlayer player) {
        StoryProgress.post(StoryProgress.advanceAll(player.server, QuestProgress.get(player.server)));
    }

    private static List<ChapterOpenedEvent> told(ServerPlayer player) {
        return CHAPTERS.stream().filter(e -> e.getOwner().equals(player.getUUID())).toList();
    }

    private static boolean cardHeld(ServerPlayer player) {
        return StoryProgress.cardHeld(QuestProgress.get(player.server), player.getUUID());
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void whoClosedTheLastChapterIsToldOnceOfTheNextOne(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        done(helper, player, "one");
        done(helper, player, "three");
        helper.assertValueEqual(told(player).stream().map(ChapterOpenedEvent::getNumber).toList(), List.of(1, 2), "both chapters closed");
        helper.assertTrue(told(player).getLast().isBeyondWritten() && !told(player).getLast().isResumed(), "past the last one written");
        try {
            Stories.set(LONGER);
            login(player);
            helper.assertValueEqual(told(player).size(), 3, "the next chapter is told");
            ChapterOpenedEvent next = told(player).getLast();
            helper.assertValueEqual(next.getNumber(), 2, "with its number");
            helper.assertTrue(next.isResumed() && next.getChapter() != null && next.getChapter().id().equals("on_c"), "as a story that goes on");
            helper.assertTrue(OFFERED.stream().anyMatch(e -> e.getOwner().equals(player.getUUID()) && e.getQuest().id().equals(W + "five")),
                    "and its quest is offered");
            login(player);
            helper.assertValueEqual(told(player).size(), 3, "only once");
            done(helper, player, "five");
            helper.assertValueEqual(told(player).getLast().getNumber(), 3, "then the story goes on as always");
            helper.assertFalse(told(player).getLast().isResumed(), "with a chapter closed now");
        } finally {
            Stories.set(SHORT);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void whoIsOfflineIsToldOfTheNextChapterWhenHeComesIn(GameTestHelper helper) {
        ServerPlayer player = offline(helper);
        QuestProgress prog = QuestProgress.get(player.server);
        done(helper, player, "one");
        done(helper, player, "three");
        try {
            Stories.set(LONGER);
            login(player);      // somebody else's: this player is in nobody's list
            helper.assertValueEqual(told(player).size(), 2, "nothing is told to who is not there");
            helper.assertValueEqual(StoryProgress.advance(Quests.book(), Quests.book().story(), prog, player.getUUID()), List.of(2),
                    "it is still to be told");
            helper.assertValueEqual(StoryProgress.advance(Quests.book(), Quests.book().story(), prog, player.getUUID()), List.of(), "once");
        } finally {
            Stories.set(SHORT);
        }
        helper.succeed();
    }

    /** The goals of the new chapter are done already: he is told of every chapter up to the one he is in. */
    @GameTest(template = "empty", batch = BATCH)
    public static void moreThanOneChapterMayOpenWhenTheStoryGoesOn(GameTestHelper helper) {
        ServerPlayer player = offline(helper);
        done(helper, player, "one");
        done(helper, player, "three");
        try {
            Stories.set(new Story(true, List.of(WRITTEN.get(0), WRITTEN.get(1), chapter("on_done", List.of(), W + "one"),
                    chapter("on_c", List.of(), W + "five"))));
            helper.assertValueEqual(StoryProgress.advance(Quests.book(), Quests.book().story(), QuestProgress.get(player.server),
                    player.getUUID()), List.of(2, 3), "the one that was missing, then the next");
        } finally {
            Stories.set(SHORT);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void theCardSaysThatTheStoryGoesOnOnlyWhenTheFileSaysSo(GameTestHelper helper) {
        helper.assertTrue(ChapterNotices.card(SHORT, 1).orElseThrow().title().equals("on_b"), "a chapter has its title");
        helper.assertTrue(ChapterNotices.card(SHORT, 2).orElseThrow().moreToCome(), "past the last one: there is more to come");
        helper.assertTrue(ChapterNotices.card(LONGER, 4).isEmpty(), "a story that is over says nothing");

        List<ValidationIssue> issues = new ArrayList<>();
        Story read = StoryLoader.parse(FrontierQuests.id("story"), JsonParser.parseString("""
                {"more_to_come": true, "chapters": []}"""), issues);
        helper.assertTrue(read.moreToCome() && !read.partial() && issues.isEmpty(), "the field is read: " + issues);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void theCardHeldBackIsSavedAndShownOnceNothingHoldsIt(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        BUSY.add(player.getUUID());
        done(helper, player, "one");
        helper.assertTrue(cardHeld(player), "something holds the card back");
        ChapterCardHold.release(player);
        helper.assertTrue(cardHeld(player), "it still does");
        var registries = helper.getLevel().registryAccess();
        OwnerData data = QuestProgress.get(player.server).owner(player.getUUID());
        helper.assertTrue(OwnerData.load(data.save(registries), registries).chapterCardHeld, "saved with the player");
        BUSY.remove(player.getUUID());
        ChapterCardHold.release(player);
        helper.assertFalse(cardHeld(player), "shown");

        ServerPlayer away = offline(helper);
        done(helper, away, "one");
        helper.assertTrue(cardHeld(away), "the card of a player who is not there waits for his login");
        helper.succeed();
    }
}
