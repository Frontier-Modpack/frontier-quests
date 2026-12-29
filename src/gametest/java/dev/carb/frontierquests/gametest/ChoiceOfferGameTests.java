package dev.carb.frontierquests.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.api.quest.ValidationReport;
import dev.carb.frontierquests.api.view.OfferChoices;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.net.JournalPackets;
import dev.carb.frontierquests.net.OfferedToasts;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.QuestLoader;
import dev.carb.frontierquests.quest.QuestValidator;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.view.JournalView;
import dev.carb.frontierquests.view.QuestViews;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A choice offered as one: the answers of a {@code choices} entry are one offer with the dilemma and an answer each,
 * an answer accepts its
 * quest and closes the others, the journal holds none of them, and the validator refuses the choices that cannot work.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class ChoiceOfferGameTests {
    private static final String P = "test_offer_pick/", W = "test_offer_pick_world/", GIVER = "test_offer_pick_npc",
            WORLD_GIVER = "test_offer_pick_world_npc";

    private static ServerPlayer player(GameTestHelper helper, String name) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
    }

    /** Three ways of one choice are one offer in the giver's window; an answer takes its way and closes the other two. */
    @GameTest(template = "empty")
    public static void choiceOfThreeIsOneOffer(GameTestHelper helper) {
        ServerPlayer player = player(helper, "fq-pick");
        List<QuestView> views = QuestViews.forGiver(player, GIVER);
        List<OfferChoices.Group> groups = OfferChoices.groups(views);
        helper.assertValueEqual(groups.size(), 1, "one choice among the offers: " + views.stream().map(QuestView::id).toList());
        OfferChoices.Group group = groups.get(0);
        helper.assertValueEqual(group.answers().stream().map(QuestView::id).sorted().toList(),
                List.of(P + "way_x", P + "way_y", P + "way_z"), "its three answers");
        helper.assertValueEqual(group.answers().stream().map(v -> v.info().choice().orElseThrow().label()).sorted().toList(),
                List.of("The X way", "The Y way", "The Z way"), "each answer with its label");
        QuestView page = group.page();
        helper.assertTrue(page.id().equals(P + "how_to_help") && page.info().title().equals("How to Help")
                        && page.info().description().startsWith("The giver cannot decide") && page.info().tasks().isEmpty()
                        && page.info().keyBase().equals("quest.frontier_quests.test_offer_pick.how_to_help")
                        && page.dyn().status() == QuestStatus.OFFERED,
                "the choice reads as one page: its own title and dilemma, no tasks");
        helper.assertTrue(OfferChoices.of(views, P + "plain_1").isEmpty(), "a plain offer is no choice");
        String labelKey = group.answers().get(0).info().choice().orElseThrow().labelKey();
        helper.assertTrue(labelKey.endsWith(".choice_label") && labelKey.startsWith("quest.frontier_quests.test_offer_pick.way_"),
                "the label translates under the quest's key: " + labelKey);

        // the page with the choice travels to the client
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), helper.getLevel().registryAccess());
        QuestView.CODEC.encode(buf, group.answers().get(1));
        var sent = group.answers().get(1).info().choice().orElseThrow();
        var got = QuestView.CODEC.decode(buf).info().choice().orElseThrow();
        helper.assertTrue(got.id().equals(sent.id()) && got.label().equals(sent.label()) && got.labelKey().equals(sent.labelKey())
                && got.description().equals(sent.description()) && got.icon().is(sent.icon().getItem()), "codec round trip");

        // the toast counts the choice once, under its title
        JournalPackets.OfferedToast toast = OfferedToasts.packet(new OfferedToasts.Batch(GIVER,
                List.of(q(P + "way_x"), q(P + "way_y"), q(P + "way_z"), q(P + "plain_1"))), choice -> true);
        helper.assertTrue(toast.count() == 2 && toast.title().equals("How to Help"), "the toast: the choice and the plain offer");

        helper.assertValueEqual(QuestStates.accept(player, P + "way_y"), AcceptResult.OK, "answer Y");
        helper.assertValueEqual(QuestStates.status(player, P + "way_y"), QuestStatus.ACTIVE, "Y is under way, a quest like any other");
        helper.assertTrue(QuestStates.status(player, P + "way_x") == QuestStatus.LOCKED
                && QuestStates.status(player, P + "way_z") == QuestStatus.LOCKED, "X and Z are closed");
        helper.assertTrue(OfferChoices.groups(QuestViews.forGiver(player, GIVER)).isEmpty(), "no choice left");
        helper.succeed();
    }

    /** With a single answer still offered it is an ordinary offer: the choice opens only with two or more. */
    @GameTest(template = "empty")
    public static void singleAnswerIsAPlainOffer(GameTestHelper helper) {
        ServerPlayer player = player(helper, "fq-pick-one");
        List<QuestView> views = QuestViews.forGiver(player, GIVER).stream()
                .filter(v -> !v.id().equals(P + "way_y") && !v.id().equals(P + "way_z")).toList();
        helper.assertTrue(OfferChoices.groups(views).isEmpty() && OfferChoices.of(views, P + "way_x").isEmpty(),
                "one answer alone is no choice");
        helper.succeed();
    }

    /**
     * The journal holds no offer: not the ones in front, not the ones waiting behind, not the answers of a
     * choice. They stay with the
     * giver: its window still gives the offers in front, the waiting ones and the choice grouped as one.
     */
    @GameTest(template = "empty")
    public static void journalHoldsNoOffer(GameTestHelper helper) {
        ServerPlayer player = player(helper, "fq-pick-journal");
        helper.assertValueEqual(QuestStates.accept(player, P + "plain_1"), AcceptResult.OK, "accept plain 1");
        helper.assertValueEqual(QuestStates.complete(player, P + "plain_1"), CompleteResult.OK, "finish plain 1: the giver is known");
        List<QuestView> journal = JournalView.of(player).quests();
        // a quest to join from a player of another test is rightly there: nothing of this giver, and no plain offer
        helper.assertTrue(journal.stream().noneMatch(v -> v.dyn().status() == QuestStatus.OFFERED
                        && (v.info().giver().equals(Optional.of(GIVER)) || !v.dyn().joinable())),
                "no offer in the journal: " + journal.stream().map(v -> v.id() + "=" + v.dyn().status()).toList());
        helper.assertTrue(journal.stream().anyMatch(v -> v.id().equals(P + "plain_1") && v.dyn().status() == QuestStatus.COMPLETED),
                "the quest taken stays, completed");
        helper.assertTrue(QuestStates.waiting(player, GIVER).stream().anyMatch(q -> q.id().equals(P + "plain_3")),
                "plain 3 waits behind plain 2, with the giver");
        List<QuestView> window = QuestViews.forGiver(player, GIVER);
        helper.assertTrue(window.stream().anyMatch(v -> v.id().equals(P + "plain_2") && v.dyn().status() == QuestStatus.OFFERED),
                "the window of the giver still offers plain 2");
        helper.assertTrue(QuestViews.waitingForGiver(player, GIVER).stream().anyMatch(v -> v.id().equals(P + "plain_3")),
                "and plain 3 waits behind it, readable there");
        helper.assertValueEqual(OfferChoices.groups(window).size(), 1, "the window still holds the choice, as one");
        helper.succeed();
    }

    /**
     * A {@code together} choice belongs to the world, as {@code excludes} already did: once one player answered, the
     * others see that way alone, an ordinary offer, and no choice.
     */
    @GameTest(template = "empty")
    public static void togetherChoiceIsTheWorlds(GameTestHelper helper) {
        ServerPlayer first = player(helper, "fq-pick-a"), second = player(helper, "fq-pick-b");
        // the choice belongs to the world, which the test server keeps between runs: start from nobody's answer
        var server = helper.getLevel().getServer();
        for (UUID owner : List.copyOf(dev.carb.frontierquests.progress.QuestProgress.get(server).ownerIds()))
            for (String id : List.of(W + "share", W + "split"))
                QuestStates.reset(server, owner, id);
        List<QuestView> before = QuestViews.forGiver(second, WORLD_GIVER);
        helper.assertValueEqual(OfferChoices.groups(before).size(), 1, "a choice before anyone answers: "
                + before.stream().map(v -> v.id() + "=" + v.dyn().status()).toList() + " "
                + Quests.book().byGiver(WORLD_GIVER).stream().map(q -> q.id() + "=" + QuestStates.status(second, q)).toList());
        helper.assertValueEqual(QuestStates.accept(first, W + "share"), AcceptResult.OK, "the first player shares the spring");
        List<QuestView> views = QuestViews.forGiver(second, WORLD_GIVER);
        helper.assertTrue(OfferChoices.groups(views).isEmpty()
                        && views.stream().map(QuestView::id).toList().equals(List.of(W + "share")),
                "the second player is offered the way taken, alone: " + views.stream().map(QuestView::id).toList());
        helper.succeed();
    }

    /** The validator refuses a choice that cannot work, and warns about a label nobody shows. */
    @GameTest(template = "empty")
    public static void badChoicesAreReported(GameTestHelper helper) {
        List<ValidationIssue> issues = new ArrayList<>();
        JsonElement json = JsonParser.parseString("""
                { "title": "T", "giver": "g",
                  "choices": [
                    { "id": "x/pick", "title": "Pick", "description": "D",
                      "quests": [ "x/a", "x/b", "x/elsewhere", "x/nope" ] },
                    { "id": "x/lonely", "title": "Lonely", "description": "D", "quests": [ "x/c" ] },
                    { "id": "x/a", "title": "Same id", "description": "D", "quests": [ "x/c", "x/d" ] },
                    { "id": "x/typo", "title": "T", "description": "D", "quests": [ "x/c", "x/d" ], "colour": "red" }
                  ],
                  "quests": [
                    { "id": "x/a", "title": "A", "choice_label": "A", "excludes": [ "x/b", "x/elsewhere" ], "tasks": [ { "type": "checkmark" } ] },
                    { "id": "x/b", "title": "B", "tasks": [ { "type": "checkmark" } ] },
                    { "id": "x/elsewhere", "title": "E", "giver": "h", "choice_label": "E", "tasks": [ { "type": "checkmark" } ] },
                    { "id": "x/c", "title": "C", "choice_label": "C", "excludes": [ "x/d" ], "tasks": [ { "type": "checkmark" } ] },
                    { "id": "x/d", "title": "D", "choice_label": "D", "tasks": [ { "type": "checkmark" } ] },
                    { "id": "x/stray", "title": "S", "choice_label": "S", "tasks": [ { "type": "checkmark" } ] } ] }
                """);
        QuestLine line = QuestLoader.parseLine(ResourceLocation.parse("test:x"), json,
                RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess()), issues).orElseThrow();
        helper.assertValueEqual(line.choices().size(), 4, "the choices are read");
        helper.assertTrue(issues.stream().anyMatch(i -> i.message().contains("colour")), "an unknown field of a choice is a typo: " + issues);
        ValidationReport report = QuestValidator.validate(List.of(line), issues, null);
        expect(helper, report, "x/pick", "quest 'x/b' has no choice_label");
        expect(helper, report, "x/pick", "have different givers");
        expect(helper, report, "x/pick", "'x/b' must exclude 'x/a'");
        expect(helper, report, "x/pick", "'x/b' must exclude 'x/elsewhere'");
        expect(helper, report, "x/pick", "unknown quest 'x/nope'");
        expect(helper, report, "x/lonely", "at least two quests");
        expect(helper, report, "x/a", "choice id is also a quest id");
        expect(helper, report, "x/a", "quest 'x/c' is already in choice 'x/lonely'");
        expect(helper, report, "x/stray", "choice_label without a choice");
        helper.assertTrue(report.issues().stream().noneMatch(i -> i.where().equals("x/pick") && i.message().contains("'x/a' must exclude 'x/b'")),
                "the side that is written is fine");
        helper.succeed();
    }

    private static void expect(GameTestHelper helper, ValidationReport report, String where, String message) {
        helper.assertTrue(report.has(where, message), where + ": expected '" + message + "' in " + report.issues());
    }

    private static dev.carb.frontierquests.api.quest.Quest q(String id) {
        return Quests.book().quest(id);
    }
}
