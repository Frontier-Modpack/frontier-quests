package dev.carb.frontierquests.gametest;

import com.mojang.authlib.GameProfile;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.event.QuestAcceptedEvent;
import dev.carb.frontierquests.api.event.QuestAvailabilityEvent;
import dev.carb.frontierquests.api.event.QuestCompletedEvent;
import dev.carb.frontierquests.api.event.QuestOfferedEvent;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestState;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.AbandonResult;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.GiveResult;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The quest state machine and progress storage, with fake players.
 * Every test uses its own players (random UUIDs) and does all its work inside one call, so tests
 * do not disturb each other even though the progress is one shared SavedData.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class QuestStateGameTests {
    /** Controllable time for the repeats. */
    static class TestClock implements QuestStates.Clock {
        long gameTime;
        long dayTicks;

        @Override
        public long gameTime(MinecraftServer server) {
            return gameTime;
        }

        @Override
        public long day(MinecraftServer server) {
            return dayTicks / 24000;
        }

        @Override
        public long ticksToNextDay(MinecraftServer server) {
            return 24000 - dayTicks % 24000;
        }
    }

    private static final List<Event> EVENTS = new CopyOnWriteArrayList<>();

    static {
        NeoForge.EVENT_BUS.addListener(QuestAcceptedEvent.class, EVENTS::add);
        NeoForge.EVENT_BUS.addListener(QuestCompletedEvent.class, EVENTS::add);
        NeoForge.EVENT_BUS.addListener(QuestOfferedEvent.class, EVENTS::add);
    }

    private static final String P = "test_states/";

    private static Quest q(String id) {
        Quest quest = Quests.book().quest(id.contains("/") ? id : P + id);
        if (quest == null)
            throw new GameTestAssertException("quest " + id + " did not load");
        return quest;
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "fq-" + name));
    }

    private static MinecraftServer server(GameTestHelper helper) {
        return helper.getLevel().getServer();
    }

    /** Runs the body and puts the world clock back. */
    private static void withWorldClock(Runnable body) {
        try {
            body.run();
        } finally {
            QuestStates.setClock(QuestStates.WORLD_CLOCK);
        }
    }

    private static <E extends Event> List<E> events(Class<E> type) {
        return EVENTS.stream().filter(type::isInstance).map(type::cast).toList();
    }

    private static void assertStatus(GameTestHelper helper, ServerPlayer player, String quest, QuestStatus expected) {
        helper.assertValueEqual(QuestStates.status(player, q(quest)), expected, quest + " for " + player.getGameProfile().getName());
    }

    private static void accept(GameTestHelper helper, ServerPlayer player, String quest) {
        helper.assertValueEqual(QuestStates.accept(player, P + quest), AcceptResult.OK, "accept " + quest);
    }

    private static void complete(GameTestHelper helper, ServerPlayer player, String quest) {
        helper.assertValueEqual(QuestStates.complete(player, P + quest), CompleteResult.OK, "complete " + quest);
    }

    @GameTest(template = "empty")
    public static void taskRequirementOffersWorkBeforeCompletion(GameTestHelper helper) {
        ServerPlayer a = player(helper, "signature");
        ServerPlayer b = player(helper, "other");
        withWorldClock(() -> {
            UUID owner = a.getUUID();
            assertStatus(helper, a, "after_first", QuestStatus.LOCKED);
            accept(helper, a, "seq");
            QuestStates.setProgress(a.server, owner, q("seq"), 0, 2);
            assertStatus(helper, a, "after_first", QuestStatus.LOCKED);
            long before = events(QuestOfferedEvent.class).stream()
                    .filter(e -> e.getQuest().id().equals(P + "after_first")).count();
            QuestStates.setProgress(a.server, owner, q("seq"), 0, 3);
            assertStatus(helper, a, "seq", QuestStatus.ACTIVE);
            assertStatus(helper, a, "after_first", QuestStatus.OFFERED);
            assertStatus(helper, b, "after_first", QuestStatus.LOCKED); // another player's work counts only for them
            // offered, but its giver shows it only once seq, a side quest of the same giver under way, is done
            helper.assertValueEqual(events(QuestOfferedEvent.class).stream()
                    .filter(e -> e.getQuest().id().equals(P + "after_first")).count(), before,
                    "no offer event while seq is under way");
            QuestStates.setProgress(a.server, owner, q("seq"), 0, 2);
            assertStatus(helper, a, "after_first", QuestStatus.LOCKED);
            complete(helper, a, "seq");
            assertStatus(helper, a, "after_first", QuestStatus.OFFERED);
        });
        helper.succeed();
    }

    /** OFFERED and LOCKED follow the requirements, in all/any mode; event-only quests are never offered. */
    @GameTest(template = "empty")
    public static void offeredFollowsRequirements(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        ServerPlayer b = player(helper, "b");
        withWorldClock(() -> {
            assertStatus(helper, a, "a", QuestStatus.OFFERED);
            assertStatus(helper, a, "b", QuestStatus.LOCKED);
            assertStatus(helper, a, "c", QuestStatus.LOCKED);
            assertStatus(helper, a, "any_req", QuestStatus.LOCKED);
            assertStatus(helper, a, "no_giver", QuestStatus.LOCKED);
            assertStatus(helper, a, "found", QuestStatus.LOCKED);
            helper.assertValueEqual(QuestStates.status(a, "test_states/nope"), QuestStatus.LOCKED, "unknown quest");
            helper.assertTrue(QuestStates.offered(a, "test_state_npc").stream().anyMatch(x -> x.id().equals(P + "a")), "a is on the giver's list");
            helper.assertTrue(QuestStates.offered(a, "test_state_npc").stream().noneMatch(x -> x.id().equals(P + "b")), "b is not");

            accept(helper, a, "a");
            complete(helper, a, "a");
            assertStatus(helper, a, "b", QuestStatus.OFFERED);
            assertStatus(helper, a, "c", QuestStatus.LOCKED); // needs a AND b
            assertStatus(helper, a, "any_req", QuestStatus.OFFERED); // a OR found
            assertStatus(helper, b, "b", QuestStatus.LOCKED); // b has not done a herself
            accept(helper, a, "b");
            complete(helper, a, "b");
            assertStatus(helper, a, "c", QuestStatus.OFFERED);
            helper.assertTrue(QuestStates.requirementsMet(a, q("no_giver")), "no requirements: met, but still never offered");
        });
        helper.succeed();
    }

    /** {@code requires_any} next to {@code requires}: the field, and the keys or the cheese. */
    @GameTest(template = "empty")
    public static void requiresAnyCombinesWithRequires(GameTestHelper helper) {
        String line = "test_requires_any/";
        Quest brew = q(line + "brew");
        Quest either = q(line + "either");
        ServerPlayer none = player(helper, "any-none");
        ServerPlayer one = player(helper, "any-one");
        ServerPlayer other = player(helper, "any-other");
        ServerPlayer both = player(helper, "any-both");
        withWorldClock(() -> {
            helper.assertTrue(!QuestStates.requirementsMet(none, brew), "nothing done: closed");
            helper.assertTrue(!QuestStates.requirementsMet(none, either), "none of requires_any: closed");
            finish(helper, none, line + "field");
            helper.assertTrue(!QuestStates.requirementsMet(none, brew), "requires alone is not enough");

            finish(helper, one, line + "keys");
            helper.assertTrue(QuestStates.requirementsMet(one, either), "one of requires_any opens it");
            helper.assertTrue(!QuestStates.requirementsMet(one, brew), "requires_any alone is not enough");
            finish(helper, one, line + "field");
            helper.assertTrue(QuestStates.requirementsMet(one, brew), "requires and the first of requires_any");

            finish(helper, other, line + "field");
            finish(helper, other, line + "cheese");
            helper.assertTrue(QuestStates.requirementsMet(other, brew), "requires and the second of requires_any");

            for (String id : List.of("field", "keys", "cheese"))
                finish(helper, both, line + id);
            helper.assertTrue(QuestStates.requirementsMet(both, brew) && QuestStates.requirementsMet(both, either),
                    "both of requires_any");
        });
        helper.succeed();
    }

    /** Completes a quest of any line, as an admin does (no need to accept it). */
    private static void finish(GameTestHelper helper, ServerPlayer player, String quest) {
        helper.assertValueEqual(QuestStates.complete(player, quest), CompleteResult.OK, "complete " + quest);
    }

    /** Sister quests with {@code excludes}: taking one closes the others, for that player only. */
    @GameTest(template = "empty")
    public static void excludesClosesSisterQuests(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        ServerPlayer b = player(helper, "b");
        withWorldClock(() -> {
            assertStatus(helper, a, "pick_x", QuestStatus.OFFERED);
            assertStatus(helper, a, "pick_y", QuestStatus.OFFERED);
            accept(helper, a, "pick_x");
            assertStatus(helper, a, "pick_x", QuestStatus.ACTIVE);
            assertStatus(helper, a, "pick_y", QuestStatus.LOCKED);
            assertStatus(helper, a, "pick_z", QuestStatus.LOCKED);
            helper.assertValueEqual(QuestStates.accept(a, P + "pick_y"), AcceptResult.NOT_OFFERED, "closed sister");
            assertStatus(helper, b, "pick_y", QuestStatus.OFFERED); // b has not chosen yet
            complete(helper, a, "pick_x");
            assertStatus(helper, a, "pick_x", QuestStatus.COMPLETED);
            assertStatus(helper, a, "pick_z", QuestStatus.LOCKED);
        });
        helper.succeed();
    }

    /** Accepting makes a quest active for that player only, and only from OFFERED. */
    @GameTest(template = "empty")
    public static void acceptIsForThePlayer(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        ServerPlayer b = player(helper, "b");
        withWorldClock(() -> {
            helper.assertValueEqual(QuestStates.accept(a, P + "b"), AcceptResult.NOT_OFFERED, "locked");
            helper.assertValueEqual(QuestStates.accept(a, P + "found"), AcceptResult.NOT_OFFERED, "event-only");
            helper.assertValueEqual(QuestStates.accept(a, P + "nope"), AcceptResult.UNKNOWN_QUEST, "unknown");
            accept(helper, a, "a");
            assertStatus(helper, a, "a", QuestStatus.ACTIVE);
            assertStatus(helper, b, "a", QuestStatus.OFFERED);
            helper.assertValueEqual(QuestStates.accept(a, P + "a"), AcceptResult.ALREADY_ACTIVE, "twice");
            helper.assertTrue(events(QuestAcceptedEvent.class).stream().anyMatch(e -> e.getOwner().equals(a.getUUID())
                    && e.getPlayer() == a && e.getQuest().id().equals(P + "a")), "accepted event for the player");
            accept(helper, b, "a");
            complete(helper, a, "a");
            helper.assertValueEqual(QuestStates.accept(a, P + "a"), AcceptResult.ALREADY_COMPLETED, "done");
            assertStatus(helper, b, "a", QuestStatus.ACTIVE); // b still has her own to finish
        });
        helper.succeed();
    }

    /** A fixed quest is handed over by the game, again each time; it stays pinned, is not abandoned and is never offered. */
    @GameTest(template = "empty")
    public static void fixedQuestRules(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        withWorldClock(() -> {
            helper.assertFalse(QuestStates.offered(a, "test_state_npc").stream().anyMatch(x -> x.id().equals(P + "fixed_q")), "never offered");
            helper.assertTrue(dev.carb.frontierquests.api.FrontierQuestsApi.get().give(a, P + "fixed_q"), "handed over");
            assertStatus(helper, a, "fixed_q", QuestStatus.ACTIVE);
            helper.assertValueEqual(dev.carb.frontierquests.view.Pins.valid(a).get(0), P + "fixed_q", "pinned first");
            helper.assertFalse(dev.carb.frontierquests.view.Pins.unpin(a, P + "fixed_q"), "stays pinned");
            helper.assertValueEqual(QuestStates.abandon(a, P + "fixed_q"), AbandonResult.FIXED_QUEST, "no abandon");
            assertStatus(helper, a, "fixed_q", QuestStatus.ACTIVE);
            dev.carb.frontierquests.api.FrontierQuestsApi.get().complete(a, P + "fixed_q");
            assertStatus(helper, a, "fixed_q", QuestStatus.COMPLETED);
            helper.assertTrue(dev.carb.frontierquests.api.FrontierQuestsApi.get().give(a, P + "fixed_q"), "handed over again");
            assertStatus(helper, a, "fixed_q", QuestStatus.ACTIVE);
        });
        helper.succeed();
    }

    /** Only optional, accepted, non-found quests can be abandoned; a repeat in progress goes back to completed. */
    @GameTest(template = "empty")
    public static void abandonRules(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        withWorldClock(() -> {
            helper.assertValueEqual(QuestStates.abandon(a, P + "optional"), AbandonResult.NOT_ACTIVE, "not accepted");
            helper.assertValueEqual(QuestStates.abandon(a, P + "nope"), AbandonResult.UNKNOWN_QUEST, "unknown");
            accept(helper, a, "main_q");
            helper.assertValueEqual(QuestStates.abandon(a, P + "main_q"), AbandonResult.MAIN_QUEST, "main");
            assertStatus(helper, a, "main_q", QuestStatus.ACTIVE);

            accept(helper, a, "optional");
            QuestStates.addProgress(server(helper), a.getUUID(), q("optional"), 0, 2);
            helper.assertValueEqual(QuestStates.abandon(a, P + "optional"), AbandonResult.OK, "optional");
            assertStatus(helper, a, "optional", QuestStatus.OFFERED);
            helper.assertTrue(QuestStates.state(a, q("optional")) == null, "state removed");
            accept(helper, a, "optional");
            helper.assertValueEqual(QuestStates.progress(server(helper), a.getUUID(), q("optional"), 0), 0L, "progress lost");

            helper.assertValueEqual(QuestStates.give(a, P + "found"), GiveResult.OK, "found");
            helper.assertValueEqual(QuestStates.abandon(a, P + "found"), AbandonResult.FOUND_QUEST, "found quests stay");

            // a daily repeat that was done once: abandoning today's go returns to the completed state
            QuestStates.Clock real = QuestStates.WORLD_CLOCK;
            TestClock clock = new TestClock();
            QuestStates.setClock(clock);
            accept(helper, a, "daily");
            complete(helper, a, "daily");
            clock.dayTicks = 24000;
            accept(helper, a, "daily");
            helper.assertValueEqual(QuestStates.abandon(a, P + "daily"), AbandonResult.OK, "abandon a repeat");
            assertStatus(helper, a, "daily", QuestStatus.OFFERED); // new day: available again
            helper.assertValueEqual(QuestStates.state(a, q("daily")).completions(), 1, "the earlier completion is kept");
            QuestStates.setClock(real);
        });
        helper.succeed();
    }

    /** A found quest is received once per player: the second give is refused unless forced. */
    @GameTest(template = "empty")
    public static void giveIsOnceOnly(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        ServerPlayer b = player(helper, "b");
        withWorldClock(() -> {
            helper.assertTrue(!QuestStates.hasReceived(a, q("found")), "not received yet");
            helper.assertValueEqual(QuestStates.give(a, P + "found"), GiveResult.OK, "first give");
            assertStatus(helper, a, "found", QuestStatus.ACTIVE);
            helper.assertTrue(!QuestStates.hasReceived(b, q("found")), "another player has not received it");
            helper.assertValueEqual(QuestStates.give(b, P + "found"), GiveResult.OK, "each player finds it once");
            helper.assertValueEqual(QuestStates.give(a, P + "found"), GiveResult.ALREADY_RECEIVED, "not twice");
            complete(helper, a, "found");
            helper.assertValueEqual(QuestStates.give(a, P + "found"), GiveResult.ALREADY_RECEIVED, "still once only after completing");
            helper.assertValueEqual(QuestStates.give(a, P + "found", true), GiveResult.OK, "forced by an admin");
            assertStatus(helper, a, "found", QuestStatus.ACTIVE);
            helper.assertValueEqual(QuestStates.state(a, q("found")).completions(), 1, "forcing keeps the count");
            helper.assertValueEqual(QuestStates.give(a, P + "nope"), GiveResult.UNKNOWN_QUEST, "unknown");
            // a plain quest can be given too (admin), once while it is active
            helper.assertValueEqual(QuestStates.give(a, P + "optional"), GiveResult.OK, "give a normal quest");
            helper.assertValueEqual(QuestStates.give(a, P + "optional"), GiveResult.ALREADY_ACTIVE, "already active");
        });
        helper.succeed();
    }

    /** Completing posts the completed event for the completer and offered events for what it opens to them. */
    @GameTest(template = "empty")
    public static void completeFiresEvents(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        withWorldClock(() -> {
            int mark = EVENTS.size();
            accept(helper, a, "a");
            complete(helper, a, "a");
            List<Event> fresh = EVENTS.subList(mark, EVENTS.size());
            List<QuestCompletedEvent> completed = fresh.stream().filter(e -> e instanceof QuestCompletedEvent).map(e -> (QuestCompletedEvent) e).toList();
            helper.assertValueEqual(completed.size(), 1, "one completed event");
            helper.assertTrue(completed.get(0).getCompleter() == a && completed.get(0).getOwner().equals(a.getUUID())
                    && completed.get(0).getQuest().id().equals(P + "a"), "completer and owner a");
            Set<String> offered = new java.util.HashSet<>();
            for (Event e : fresh)
                if (e instanceof QuestOfferedEvent o && o.getOwner().equals(a.getUUID()))
                    offered.add(o.getQuest().id());
            // while a was under way its line held the giver's new offers, main_q too; finishing it
            // brings main_q back and puts in front the freshest new side quest, b, which a opened today (any_req and
            // personal_needs_team, also opened today, come after it in the book); the three picks exclude each other, so
            // they come back in front together, as a choice outside the limit
            helper.assertValueEqual(offered, Set.of(P + "b", P + "main_q", P + "pick_x", P + "pick_y", P + "pick_z"), "newly offered");
            int beforePick = EVENTS.size();
            accept(helper, a, "pick_x");
            Set<String> next = new java.util.HashSet<>();
            for (Event e : List.copyOf(EVENTS.subList(beforePick, EVENTS.size())))
                if (e instanceof QuestOfferedEvent o && o.getOwner().equals(a.getUUID()))
                    next.add(o.getQuest().id());
            helper.assertValueEqual(next, Set.of(), "while pick_x is under way, its line waits");
            int beforeDone = EVENTS.size();
            complete(helper, a, "pick_x");
            Set<String> after = new java.util.HashSet<>();
            for (Event e : List.copyOf(EVENTS.subList(beforeDone, EVENTS.size())))
                if (e instanceof QuestOfferedEvent o && o.getOwner().equals(a.getUUID()))
                    after.add(o.getQuest().id());
            helper.assertValueEqual(after, Set.of(P + "b", P + "main_q"), "finishing pick_x shows the line again, b in front");
            helper.assertValueEqual(QuestStates.complete(a, P + "a"), CompleteResult.ALREADY_COMPLETED, "only once");
            helper.assertValueEqual(QuestStates.complete(a, P + "nope"), CompleteResult.UNKNOWN_QUEST, "unknown");
            QuestState state = QuestStates.state(a, q("a"));
            // the runtime gives the completer the rewards (none here) and marks them claimed, right in the event
            helper.assertTrue(state.isCompleted() && state.completions() == 1 && state.claimed(), "completed, one time, rewards claimed");
            QuestStates.markClaimed(server(helper), a.getUUID(), P + "a");
            helper.assertTrue(state.claimed(), "claimed");
            helper.assertTrue(!QuestStates.unclaimed(server(helper), a.getUUID()).contains(P + "a"), "not in the unclaimed list");

            // the player is offline: completed without an event, left unclaimed until they log in
            int mark2 = EVENTS.size();
            UUID away = UUID.randomUUID();
            QuestStates.completeOffline(server(helper), away, P + "m_done");
            helper.assertValueEqual(QuestStates.unclaimed(server(helper), away), List.of(P + "m_done"), "unclaimed");
            helper.assertTrue(EVENTS.subList(mark2, EVENTS.size()).stream().noneMatch(e -> e instanceof QuestCompletedEvent), "no completed event without a player");
            // an admin can complete a quest nobody accepted
            complete(helper, a, "m_both");
            assertStatusCompleted(helper, a, "m_both");
        });
        helper.succeed();
    }

    private static void assertStatusCompleted(GameTestHelper helper, ServerPlayer player, String quest) {
        assertStatus(helper, player, quest, QuestStatus.COMPLETED);
    }

    /** Daily, cooldown and max repeats come back as OFFERED, restart their progress, and show the wait. */
    @GameTest(template = "empty")
    public static void repeatsComeBack(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        TestClock clock = new TestClock();
        withWorldClock(() -> {
            QuestStates.setClock(clock);
            MinecraftServer server = server(helper);
            UUID owner = a.getUUID();

            // daily: a new game day since the last completion
            clock.dayTicks = 5 * 24000 + 100;
            accept(helper, a, "daily");
            QuestStates.setProgress(server, owner, q("daily"), 0, 2);
            complete(helper, a, "daily");
            assertStatus(helper, a, "daily", QuestStatus.COMPLETED);
            helper.assertValueEqual(QuestStates.repeatWait(a, q("daily")), 24000L - 100, "wait until tomorrow");
            clock.dayTicks = 5 * 24000 + 23999;
            assertStatus(helper, a, "daily", QuestStatus.COMPLETED);
            clock.dayTicks = 6 * 24000;
            assertStatus(helper, a, "daily", QuestStatus.OFFERED);
            helper.assertValueEqual(QuestStates.repeatWait(a, q("daily")), 0L, "available");
            helper.assertTrue(QuestStates.offered(a, "test_state_npc").stream().anyMatch(x -> x.id().equals(P + "daily")), "listed again");
            java.util.function.Consumer<QuestAvailabilityEvent> blocked = event -> {
                if (event.getPlayer().equals(owner) && event.getQuest().id().equals(P + "daily"))
                    event.setCanceled(true);
            };
            NeoForge.EVENT_BUS.addListener(QuestAvailabilityEvent.class, blocked);
            try {
                assertStatus(helper, a, "daily", QuestStatus.COMPLETED);
                helper.assertValueEqual(QuestStates.accept(a, P + "daily"), AcceptResult.ALREADY_COMPLETED,
                        "availability rules also block a repeat after its cooldown");
            } finally {
                NeoForge.EVENT_BUS.unregister(blocked);
            }
            assertStatus(helper, a, "daily", QuestStatus.OFFERED);
            accept(helper, a, "daily");
            helper.assertValueEqual(QuestStates.progress(server, owner, q("daily"), 0), 0L, "progress starts over");
            complete(helper, a, "daily");
            helper.assertValueEqual(QuestStates.state(a, q("daily")).completions(), 2, "two completions");

            // cooldown: 1h = 1000 ticks of game time after the completion
            clock.gameTime = 100;
            accept(helper, a, "cool");
            complete(helper, a, "cool");
            clock.gameTime = 1099;
            assertStatus(helper, a, "cool", QuestStatus.COMPLETED);
            helper.assertValueEqual(QuestStates.repeatWait(a, q("cool")), 1L, "one tick to go");
            clock.gameTime = 1100;
            assertStatus(helper, a, "cool", QuestStatus.OFFERED);

            // max 2: no third time
            accept(helper, a, "maxed");
            complete(helper, a, "maxed");
            assertStatus(helper, a, "maxed", QuestStatus.OFFERED);
            accept(helper, a, "maxed");
            complete(helper, a, "maxed");
            assertStatus(helper, a, "maxed", QuestStatus.COMPLETED);
            helper.assertValueEqual(QuestStates.repeatWait(a, q("maxed")), QuestStates.NEVER, "never again");
            helper.assertValueEqual(QuestStates.accept(a, P + "maxed"), AcceptResult.ALREADY_COMPLETED, "refused");
            // a quest that is not repeatable never comes back
            helper.assertValueEqual(QuestStates.repeatWait(a, q("m_done")), 0L, "never accepted: nothing to wait for");
        });
        helper.succeed();
    }

    /** Progress is clamped; in sequence mode only the current task advances; task_mode decides when the tasks are done. */
    @GameTest(template = "empty")
    public static void progressAndTaskModes(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        withWorldClock(() -> {
            MinecraftServer server = server(helper);
            UUID owner = a.getUUID();
            Quest seq = q("seq");
            helper.assertTrue(!QuestStates.setProgress(server, owner, seq, 0, 1), "not active: nothing changes");
            accept(helper, a, "seq");
            helper.assertValueEqual(QuestStates.currentTask(server, owner, seq), 0, "starts at the first task");
            helper.assertTrue(!QuestStates.addProgress(server, owner, seq, 1, 1), "task 1 waits for task 0");
            helper.assertTrue(QuestStates.addProgress(server, owner, seq, 0, 99), "clamped add");
            helper.assertValueEqual(QuestStates.progress(server, owner, seq, 0), 3L, "clamped to the target");
            helper.assertTrue(QuestStates.isTaskDone(server, owner, seq, 0), "task 0 done");
            helper.assertTrue(!QuestStates.addProgress(server, owner, seq, 0, 1), "already at the target");
            helper.assertValueEqual(QuestStates.currentTask(server, owner, seq), 1, "moved on");
            helper.assertTrue(QuestStates.addProgress(server, owner, seq, 1, 2), "task 1");
            helper.assertTrue(!QuestStates.areTasksDone(server, owner, seq), "last task missing");
            helper.assertValueEqual(QuestStates.currentTask(server, owner, seq), 2, "third task");
            helper.assertTrue(QuestStates.setProgress(server, owner, seq, 2, 1), "checkmark");
            helper.assertTrue(QuestStates.areTasksDone(server, owner, seq), "sequence done");
            helper.assertValueEqual(QuestStates.currentTask(server, owner, seq), -1, "nothing left");
            helper.assertTrue(QuestStates.addProgress(server, owner, seq, 0, -99), "a task can lose progress (items given away)");
            helper.assertValueEqual(QuestStates.progress(server, owner, seq, 0), 0L, "clamped at 0");
            helper.assertTrue(!QuestStates.setProgress(server, owner, seq, 7, 1), "no such task");

            Quest any = q("any_mode");
            accept(helper, a, "any_mode");
            helper.assertTrue(!QuestStates.areTasksDone(server, owner, any), "nothing done");
            QuestStates.setProgress(server, owner, any, 1, 4);
            helper.assertTrue(QuestStates.areTasksDone(server, owner, any), "any: one is enough");
            helper.assertTrue(QuestStates.setProgress(server, owner, any, 0, 1), "any mode: tasks are independent");

            Quest all = q("optional");
            accept(helper, a, "optional");
            QuestStates.setProgress(server, owner, all, 0, 4);
            helper.assertTrue(!QuestStates.areTasksDone(server, owner, all), "4 of 5");
            QuestStates.addProgress(server, owner, all, 0, 1);
            helper.assertTrue(QuestStates.areTasksDone(server, owner, all), "5 of 5");
            helper.assertTrue(QuestStates.resetProgress(server, owner, all), "reset");
            helper.assertValueEqual(QuestStates.progress(server, owner, all, 0), 0L, "cleared");
        });
        helper.succeed();
    }

    private static CompoundTag state(String status, long[] progress, int completions, long at, long day, boolean claimed) {
        CompoundTag tag = new CompoundTag();
        tag.putString("status", status);
        tag.putLongArray("progress", progress);
        tag.putInt("completions", completions);
        tag.putLong("at", at);
        tag.putLong("day", day);
        tag.putBoolean("claimed", claimed);
        return tag;
    }

    /** Everything stored survives save and load, ids of removed quests included; counters, flags and pins work. */
    @GameTest(template = "empty")
    public static void progressRoundTrips(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        withWorldClock(() -> {
            MinecraftServer server = server(helper);
            HolderLookup.Provider registries = server.registryAccess();
            QuestProgress prog = QuestProgress.get(server);
            UUID owner = a.getUUID();

            accept(helper, a, "seq");
            QuestStates.setProgress(server, owner, q("seq"), 0, 2);
            accept(helper, a, "daily");
            complete(helper, a, "daily");
            QuestStates.give(a, P + "found");
            QuestStates.unlock(a, List.of(ResourceLocation.parse("test:unlocked")));
            ResourceLocation iron = ResourceLocation.parse("test:freight/iron_" + UUID.randomUUID()); // the test world is kept between runs
            helper.assertTrue(prog.setCounter(iron, 128), "counter set");
            helper.assertTrue(!prog.setCounter(iron, 128), "same value: no change");
            helper.assertValueEqual(prog.counter(iron), 128L, "counter read");
            helper.assertValueEqual(prog.counter(ResourceLocation.parse("test:none")), 0L, "unset counter");
            helper.assertTrue(prog.markJoined(owner) && !prog.markJoined(owner), "join flag once");
            helper.assertTrue(prog.hasJoined(owner), "joined");
            for (String pinned : prog.pins(owner)) // accepted quests pin themselves (F2.3): start from an empty tracker
                prog.unpin(owner, pinned);
            for (int i = 0; i < 5; i++)
                helper.assertTrue(prog.pin(owner, "pin/" + i), "pin " + i);
            helper.assertTrue(!prog.pin(owner, "pin/5"), "at most five pins");
            helper.assertTrue(!prog.pin(owner, "pin/0"), "no duplicate pin");
            helper.assertTrue(prog.unpin(owner, "pin/1") && !prog.unpin(owner, "pin/1"), "unpin");
            helper.assertValueEqual(prog.pins(owner), List.of("pin/0", "pin/2", "pin/3", "pin/4"), "pins in order");

            CompoundTag saved = prog.save(new CompoundTag(), registries);
            QuestProgress loaded = QuestProgress.load(saved, registries);
            helper.assertTrue(saved.equals(loaded.save(new CompoundTag(), registries)), "save(load(save)) is the same data");
            helper.assertValueEqual(loaded.counter(iron), 128L, "counter");
            helper.assertTrue(loaded.hasJoined(owner), "join flag");
            helper.assertValueEqual(loaded.pins(owner), List.of("pin/0", "pin/2", "pin/3", "pin/4"), "pins");
            QuestState seq = loaded.state(owner, P + "seq");
            helper.assertTrue(seq.isActive() && seq.progress(0) == 2 && seq.taskCount() == 3, "active progress");
            QuestState daily = loaded.state(owner, P + "daily");
            QuestState before = prog.state(owner, P + "daily");
            helper.assertTrue(daily.isCompleted() && daily.completions() == 1 && daily.completedAt() == before.completedAt()
                    && daily.completedDay() == before.completedDay() && daily.claimed() == before.claimed(), "completed state");
            helper.assertTrue(loaded.owner(owner).received().contains(P + "found"), "received");
            helper.assertTrue(loaded.owner(owner).unlocked().contains(ResourceLocation.parse("test:unlocked")), "unlocked");

            // a quest that left the book stays on disk and is ignored
            CompoundTag edited = saved.copy();
            CompoundTag ownerTag = edited.getCompound("owners").getCompound(owner.toString());
            ownerTag.getCompound("quests").put("removed/long_gone", state("active", new long[] {3}, 0, -1, -1, false));
            QuestProgress withGhost = QuestProgress.load(edited, registries);
            helper.assertValueEqual(withGhost.state(owner, "removed/long_gone").progress(0), 3L, "unknown quest kept");
            helper.assertTrue(withGhost.save(new CompoundTag(), registries).equals(edited), "and written back");
            Set<String> active = new java.util.HashSet<>();
            loaded.forEachActive((o, id, s) -> {
                if (o.equals(owner))
                    active.add(id);
            });
            helper.assertValueEqual(active, Set.of(P + "seq", P + "found"), "forEachActive sees the active quests");
            helper.assertTrue(prog.setCounter(iron, 0) && prog.counters().get(iron) == null, "a zero counter is not stored");
        });
        helper.succeed();
    }

    /**
     * A quest done one player at a time: taken by one, closed to the others until
     * he gives it up or finishes it; a repeat waits out its cooldown for everybody, a quest that does not repeat closes.
     */
    @GameTest(template = "empty")
    public static void oneAtATimeIsDoneByOnePlayer(GameTestHelper helper) {
        ServerPlayer a = player(helper, "one-a");
        ServerPlayer b = player(helper, "one-b");
        TestClock clock = new TestClock();
        withWorldClock(() -> {
            QuestStates.setClock(clock);
            String weekly = "test_one_at_a_time/weekly", once = "test_one_at_a_time/once";
            // the runs of earlier test worlds' players would close the quests to these two: forget them
            MinecraftServer server = server(helper);
            for (UUID owner : List.copyOf(QuestProgress.get(server).ownerIds()))
                for (String id : List.of(weekly, once))
                    QuestStates.reset(server, owner, id);
            clock.gameTime = 100;
            assertStatus(helper, a, weekly, QuestStatus.OFFERED);
            assertStatus(helper, b, weekly, QuestStatus.OFFERED);
            helper.assertValueEqual(QuestStates.accept(a, weekly), AcceptResult.OK, "a takes it");
            assertStatus(helper, b, weekly, QuestStatus.LOCKED);
            helper.assertValueEqual(QuestStates.accept(b, weekly), AcceptResult.NOT_OFFERED, "b cannot while a has it");
            helper.assertValueEqual(QuestStates.abandon(a, weekly), AbandonResult.OK, "a gives it up");
            assertStatus(helper, b, weekly, QuestStatus.OFFERED);
            helper.assertValueEqual(QuestStates.accept(b, weekly), AcceptResult.OK, "b takes it");
            assertStatus(helper, a, weekly, QuestStatus.LOCKED);
            helper.assertValueEqual(QuestStates.complete(b, weekly), CompleteResult.OK, "b finishes it");
            helper.assertTrue(QuestStates.state(a, q(weekly)) == null, "nothing of b's run is a's");
            clock.gameTime = 1099;
            assertStatus(helper, a, weekly, QuestStatus.LOCKED);
            assertStatus(helper, b, weekly, QuestStatus.COMPLETED);
            clock.gameTime = 1100;
            assertStatus(helper, a, weekly, QuestStatus.OFFERED);
            assertStatus(helper, b, weekly, QuestStatus.OFFERED);
            helper.assertValueEqual(QuestStates.accept(a, weekly), AcceptResult.OK, "a's turn");
            helper.assertValueEqual(QuestStates.complete(a, weekly), CompleteResult.OK, "a finishes it");
            clock.gameTime = 1500;
            assertStatus(helper, b, weekly, QuestStatus.COMPLETED);
            helper.assertValueEqual(QuestStates.repeatWait(b, q(weekly)), 600L, "b waits out a's run");

            helper.assertValueEqual(QuestStates.accept(b, once), AcceptResult.OK, "b takes the one-off");
            helper.assertValueEqual(QuestStates.complete(b, once), CompleteResult.OK, "b finishes it");
            assertStatus(helper, a, once, QuestStatus.LOCKED);
            clock.gameTime = 1_000_000;
            assertStatus(helper, a, once, QuestStatus.LOCKED);
        });
        helper.succeed();
    }
}
