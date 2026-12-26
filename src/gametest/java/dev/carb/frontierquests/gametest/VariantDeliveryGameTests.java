package dev.carb.frontierquests.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.net.JournalPackets;
import dev.carb.frontierquests.net.JournalSync;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.quest.QuestLoader;
import dev.carb.frontierquests.quest.QuestText;
import dev.carb.frontierquests.quest.QuestValidator;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.runtime.Delivery;
import dev.carb.frontierquests.runtime.QuestRuntime;
import dev.carb.frontierquests.api.view.QuestInfo;
import dev.carb.frontierquests.view.QuestViews;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import dev.carb.frontierquests.api.quest.DeliverResult;
import dev.carb.frontierquests.api.quest.QuestPreview;

/**
 * Description variants chosen by counters, and {@code deliver} tasks handed to an NPC other than the quest's giver.
 * Quests are in test_variants.json: Alden gives them, Wren takes some of the items.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class VariantDeliveryGameTests {
    private static final String V = "test_variants/";
    private static final String ALDEN = "test_va_alden", WREN = "test_va_wren", MAREN = "test_va_maren";
    private static final ResourceLocation ROWAN_AWAY = ResourceLocation.parse("test_va:rowan_away");
    private static final ResourceLocation OWN_WORD = ResourceLocation.parse("test_va:own_word");

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "va-" + name));
        p.setPos(helper.absoluteVec(new Vec3(1, 2, 1)));
        return p;
    }

    private static MinecraftServer server(GameTestHelper helper) {
        return helper.getLevel().getServer();
    }

    private static Quest quest(String id) {
        Quest quest = Quests.book().quest(V + id);
        if (quest == null)
            throw new GameTestAssertException("quest " + id + " did not load");
        return quest;
    }

    private static void accept(GameTestHelper helper, ServerPlayer p, String id) {
        helper.assertValueEqual(QuestStates.accept(p, V + id), AcceptResult.OK, "accept " + id);
    }

    private static void give(ServerPlayer p, Item item, int n) {
        p.getInventory().add(new ItemStack(item, n));
    }

    private static long progress(GameTestHelper helper, ServerPlayer p, String id, int task) {
        return QuestStates.progress(server(helper), p.getUUID(), quest(id), task);
    }

    private static Optional<QuestPreview> preview(ServerPlayer p, String giver, String id) {
        return Delivery.preview(p, giver).stream().filter(q -> q.quest().id().equals(V + id)).findFirst();
    }

    private static QuestInfo page(ServerPlayer p, String id) {
        return QuestViews.page(p, quest(id)).info();
    }

    private static List<QuestInfo> sentPages(ServerPlayer p, String id) {
        List<JournalPackets.Sync> out = new ArrayList<>();
        JournalSync.flush(p, out::add);
        return out.stream().flatMap(s -> s.infos().stream()).filter(i -> i.id().equals(V + id)).toList();
    }

    // --- description variants ---

    /** The world counter at 0 keeps the base description; at 1 the variant's, sent again to the journal; back at 0 the base. */
    @GameTest(template = "empty")
    public static void worldCounterPicksTheVariant(GameTestHelper helper) {
        MinecraftServer server = server(helper);
        QuestRuntime.setCounter(server, ROWAN_AWAY, 0);   // the test world is kept between runs
        ServerPlayer a = player(helper, "wed");
        accept(helper, a, "barn_dance");
        helper.assertTrue(Quests.book().variantsRead(ROWAN_AWAY) && Quests.book().variantsRead(OWN_WORD)
                && !Quests.book().variantsRead(ResourceLocation.parse("test_va:never")), "the book knows which counters the variants read");

        QuestInfo base = page(a, "barn_dance");
        helper.assertValueEqual(base.variant(), "", "counter at 0: no variant");
        helper.assertValueEqual(base.description(), "Rowan will play the fiddle.", "base description");
        helper.assertValueEqual(sentPages(a, "barn_dance").size(), 1, "first sync sends the page");

        QuestRuntime.setCounter(server, ROWAN_AWAY, 1);
        QuestInfo away = page(a, "barn_dance");
        helper.assertValueEqual(away.variant(), "rowan_away", "counter at 1: the variant");
        helper.assertValueEqual(away.description(), "Rowan is away; somebody else plays the fiddle.", "variant description");
        helper.assertTrue(page(a, "barn_dance") == away, "the variant page is cached");
        List<QuestInfo> sent = sentPages(a, "barn_dance");
        helper.assertTrue(sent.size() == 1 && sent.get(0).variant().equals("rowan_away"), "the change reaches the client: " + sent);
        helper.assertTrue(sentPages(a, "barn_dance").isEmpty(), "nothing more to send");

        QuestRuntime.setCounter(server, ROWAN_AWAY, 0);
        helper.assertTrue(page(a, "barn_dance") == base, "back to the base page");
        helper.succeed();
    }

    /** A player counter picks a variant for that player only; the first variant that holds wins. */
    @GameTest(template = "empty")
    public static void playerCounterPicksTheVariantForThatPlayer(GameTestHelper helper) {
        MinecraftServer server = server(helper);
        QuestRuntime.setCounter(server, ROWAN_AWAY, 0);
        ServerPlayer a = player(helper, "pa"), b = player(helper, "pb");
        QuestRuntime.setPlayerCounter(server, a.getUUID(), OWN_WORD, 1, null);
        helper.assertValueEqual(page(a, "barn_dance").variant(), "", "below the count");
        QuestRuntime.setPlayerCounter(server, a.getUUID(), OWN_WORD, 2, null);
        helper.assertValueEqual(page(a, "barn_dance").variant(), "own_word", "reached");
        helper.assertValueEqual(page(b, "barn_dance").variant(), "", "another player keeps the base");
        QuestRuntime.setCounter(server, ROWAN_AWAY, 1);
        helper.assertValueEqual(page(a, "barn_dance").variant(), "rowan_away", "the first variant wins");
        QuestRuntime.setCounter(server, ROWAN_AWAY, 0);
        helper.succeed();
    }

    /** A variant may wait for a quest the player completed (a townsman named once he has come): that player only. */
    @GameTest(template = "empty")
    public static void completedQuestPicksTheVariant(GameTestHelper helper) {
        ServerPlayer a = player(helper, "qa"), b = player(helper, "qb");
        helper.assertValueEqual(page(a, "ask_the_newcomer").variant(), "", "nobody has come");
        FrontierQuestsApi.get().trigger(a, ResourceLocation.parse("test_va:newcomer"));
        helper.assertValueEqual(page(a, "ask_the_newcomer").variant(), "", "under way is not enough");
        QuestStates.complete(a, V + "newcomer_arrives");
        helper.assertValueEqual(page(a, "ask_the_newcomer").variant(), "here", "completed: the variant");
        helper.assertValueEqual(page(b, "ask_the_newcomer").variant(), "", "another player keeps the base");
        helper.succeed();
    }

    /** Variant keys are translation keys like the others; mistakes are reported, a good variant is clean. */
    @GameTest(template = "empty")
    public static void variantsAreValidatedAndTranslatable(GameTestHelper helper) {
        helper.assertTrue(QuestText.translations(quest("barn_dance")).containsKey("quest.frontier_quests.test_variants.barn_dance.variant.rowan_away.description"),
                "variant key exported: " + QuestText.translations(quest("barn_dance")).keySet());
        List<ValidationIssue> issues = new ArrayList<>();
        JsonElement json = JsonParser.parseString("""
                { "title": "T", "giver": "g", "quests": [
                  { "id": "x/good", "title": "Good", "description": "Base.", "tasks": [ { "type": "checkmark" } ],
                    "variants": [ { "id": "a", "when": { "counter": "x:c", "scope": "world" }, "description": "A." } ] },
                  { "id": "x/bad", "title": "Bad", "tasks": [ { "type": "checkmark" } ],
                    "variants": [ { "id": "dup", "when": { "counter": "x:c", "count": 0 }, "description": "A." },
                                  { "id": "dup", "when": { "counter": "x:c", "scope": "player" }, "description": " " },
                                  { "id": "Bad Id", "when": { "counter": "x:c" }, "description": "C." } ] } ] }
                """);
        QuestLine line = QuestLoader.parseLine(ResourceLocation.parse("test:x"), json,
                RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess()), issues).orElseThrow();
        helper.assertTrue(issues.isEmpty(), "variants is a known field: " + issues);
        helper.assertValueEqual(line.quests().get(1).variants().size(), 3, "parsed");
        var report = QuestValidator.validate(List.of(line), issues, null);
        helper.assertTrue(report.issues().stream().noneMatch(i -> i.where().equals("x/good")), "good one is clean: " + report.issues());
        helper.assertTrue(report.has("x/bad", "below 1"), "count 0 reported");
        helper.assertTrue(report.has("x/bad", "duplicate variant id"), "duplicate reported");
        helper.assertTrue(report.has("x/bad", "has no description"), "empty description reported");
        helper.assertTrue(report.has("x/bad", "lower case"), "bad id reported: " + report.issues());
        helper.succeed();
    }

    // --- delivering to another NPC ---

    /** Alden gives the quest; the fish go to Wren, the iron to Alden, and Alden closes it. */
    @GameTest(template = "empty")
    public static void deliverTaskGoesToItsOwnGiver(GameTestHelper helper) {
        ServerPlayer a = player(helper, "busy");
        accept(helper, a, "keep_wren_busy");
        give(a, Items.COD, 3);
        give(a, Items.IRON_INGOT, 2);
        helper.assertValueEqual(page(a, "keep_wren_busy").tasks().get(0).npc(), WREN, "the journal names Wren for the fish");
        helper.assertValueEqual(page(a, "keep_wren_busy").tasks().get(1).npc(), ALDEN, "and Alden for the iron");

        QuestPreview atAlden = preview(a, ALDEN, "keep_wren_busy").orElseThrow();
        helper.assertTrue(atAlden.closesHere() && atAlden.tasks().size() == 1 && atAlden.tasks().get(0).task() == 1, "Alden takes only the iron");
        QuestPreview atWren = preview(a, WREN, "keep_wren_busy").orElseThrow();
        helper.assertTrue(!atWren.closesHere() && atWren.tasks().size() == 1 && atWren.tasks().get(0).task() == 0, "Wren takes only the fish");

        Delivery.deliver(a, ALDEN, V + "keep_wren_busy");
        helper.assertValueEqual(a.getInventory().countItem(Items.COD), 3, "Alden leaves the fish");
        helper.assertValueEqual(progress(helper, a, "keep_wren_busy", 1), 2L, "iron handed to Alden");
        helper.assertValueEqual(QuestStates.status(a, V + "keep_wren_busy"), QuestStatus.ACTIVE, "not done yet");

        DeliverResult wren = Delivery.deliver(a, WREN);
        helper.assertTrue(wren.completed().isEmpty(), "Wren does not close Alden's quest");
        helper.assertValueEqual(a.getInventory().countItem(Items.COD), 0, "Wren took the fish");
        helper.assertValueEqual(progress(helper, a, "keep_wren_busy", 0), 3L, "fish counted");
        helper.assertValueEqual(QuestStates.status(a, V + "keep_wren_busy"), QuestStatus.ACTIVE, "waits for Alden");
        helper.assertTrue(!preview(a, WREN, "keep_wren_busy").orElseThrow().ready(a), "not a report for Wren");
        helper.assertTrue(preview(a, ALDEN, "keep_wren_busy").orElseThrow().ready(a), "a ready report for Alden");

        helper.assertValueEqual(Delivery.deliver(a, ALDEN).completed().size(), 1, "Alden closes it");
        helper.assertValueEqual(QuestStates.status(a, V + "keep_wren_busy"), QuestStatus.COMPLETED, "completed");
        helper.succeed();
    }

    /** A quest whose only delivery is for Wren: Alden's button takes nothing, Wren's does, then Alden closes it. */
    @GameTest(template = "empty")
    public static void onlyTheNamedGiverTakesTheItems(GameTestHelper helper) {
        ServerPlayer a = player(helper, "only");
        accept(helper, a, "only_wren");
        give(a, Items.SALMON, 2);
        QuestPreview atAlden = preview(a, ALDEN, "only_wren").orElseThrow();
        helper.assertTrue(atAlden.tasks().isEmpty() && !atAlden.ready(a), "nothing for Alden yet");
        helper.assertTrue(!Delivery.deliver(a, ALDEN, V + "only_wren").changed(), "Alden takes nothing");
        helper.assertValueEqual(a.getInventory().countItem(Items.SALMON), 2, "salmon kept");
        helper.assertTrue(Delivery.preview(a, "test_va_nobody").isEmpty(), "another NPC has nothing to do with it");

        helper.assertTrue(Delivery.deliver(a, WREN, V + "only_wren").changed(), "Wren takes the salmon");
        helper.assertValueEqual(QuestStates.status(a, V + "only_wren"), QuestStatus.ACTIVE, "still Alden's to close");
        helper.assertValueEqual(Delivery.deliver(a, ALDEN, V + "only_wren").completed().size(), 1, "Alden closes it");
        helper.succeed();
    }

    /** In a sequence Alden's task waits for Wren's, which comes first. */
    @GameTest(template = "empty")
    public static void sequenceWaitsForTheOtherGiver(GameTestHelper helper) {
        ServerPlayer a = player(helper, "seq");
        accept(helper, a, "wren_first");
        give(a, Items.PUFFERFISH, 1);
        give(a, Items.GOLD_INGOT, 1);
        Delivery.deliver(a, ALDEN);
        helper.assertValueEqual(a.getInventory().countItem(Items.GOLD_INGOT), 1, "Alden waits for Wren's task");
        Delivery.deliver(a, WREN);
        helper.assertValueEqual(a.getInventory().countItem(Items.PUFFERFISH), 0, "Wren took the fish");
        helper.assertValueEqual(Delivery.deliver(a, ALDEN).completed().size(), 1, "then Alden takes the gold and closes it");
        helper.assertValueEqual(a.getInventory().countItem(Items.GOLD_INGOT), 0, "gold taken");
        helper.succeed();
    }

    /** The task's giver is checked like a talk task's; a quest without a giver may deliver to a named one. */
    @GameTest(template = "empty")
    public static void deliverGiverIsValidated(GameTestHelper helper) {
        List<ValidationIssue> issues = new ArrayList<>();
        JsonElement json = JsonParser.parseString("""
                { "title": "T", "quests": [
                  { "id": "y/to_wren", "title": "To Wren", "start": [ { "type": "join" } ],
                    "tasks": [ { "type": "deliver", "item": "minecraft:cod", "giver": "wren" } ] },
                  { "id": "y/to_ghost", "title": "To nobody", "start": [ { "type": "join" } ],
                    "tasks": [ { "type": "deliver", "item": "minecraft:cod", "giver": "ghost" } ] },
                  { "id": "y/to_none", "title": "To no giver", "start": [ { "type": "join" } ],
                    "tasks": [ { "type": "deliver", "item": "minecraft:cod" } ] } ] }
                """);
        QuestLine line = QuestLoader.parseLine(ResourceLocation.parse("test:y"), json,
                RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess()), issues).orElseThrow();
        var report = QuestValidator.validate(List.of(line), issues, "wren"::equals);
        helper.assertTrue(report.issues().stream().noneMatch(i -> i.where().equals("y/to_wren")), "a named, known giver is clean: " + report.issues());
        helper.assertTrue(report.has("y/to_ghost", "unknown giver 'ghost'"), "unknown giver warned");
        helper.assertTrue(report.has("y/to_none", "no giver to deliver to"), "a deliver task with nobody to take it is an error");
        helper.succeed();
    }

    // --- a second NPC for the same task (or_giver) ---

    /** Maren's letter may be left with Alden at any time; Maren's answer is Alden's to give only while Maren is away. */
    @GameTest(template = "empty")
    public static void aSecondGiverKeepsTheMail(GameTestHelper helper) {
        boolean[] away = {false};
        FrontierQuestsApi.get().giverAwayWhen(MAREN, server -> away[0]);
        String id = V + "letter_by_mail";
        ServerPlayer a = player(helper, "mail"), b = player(helper, "hand");
        accept(helper, a, "letter_by_mail");
        give(a, Items.COD, 1);
        give(a, Items.PAPER, 1);
        var letter = page(a, "letter_by_mail").tasks().get(1);
        helper.assertTrue(letter.npc().equals(MAREN) && letter.orNpc().equals(ALDEN), "the journal names both: " + letter);
        helper.assertValueEqual(page(a, "letter_by_mail").tasks().get(0).orNpc(), "", "no second one where the task has none");

        Delivery.deliver(a, ALDEN, id);
        helper.assertValueEqual(a.getInventory().countItem(Items.COD), 0, "Alden took his fish");
        helper.assertValueEqual(a.getInventory().countItem(Items.PAPER), 1, "the same click leaves the letter, which may go to Maren");
        helper.assertTrue(preview(a, ALDEN, "letter_by_mail").isPresent() && preview(a, MAREN, "letter_by_mail").isPresent(), "both take it");
        Delivery.deliver(a, ALDEN, id);
        helper.assertValueEqual(a.getInventory().countItem(Items.PAPER), 0, "left with Alden");
        helper.assertValueEqual(progress(helper, a, "letter_by_mail", 1), 1L, "letter counted");

        helper.assertTrue(QuestRuntime.askable(a, MAREN).contains(id), "Maren in town answers");
        helper.assertFalse(QuestRuntime.askable(a, ALDEN).contains(id), "and Alden does not");
        QuestRuntime.asked(a, ALDEN, id);
        helper.assertValueEqual(progress(helper, a, "letter_by_mail", 2), 0L, "asking Alden now moves nothing");
        away[0] = true;
        helper.assertTrue(QuestRuntime.askable(a, ALDEN).contains(id), "Maren away: Alden has the answer");
        QuestRuntime.asked(a, ALDEN, id);
        helper.assertValueEqual(progress(helper, a, "letter_by_mail", 2), 1L, "taken from Alden");

        accept(helper, b, "letter_by_mail");
        give(b, Items.COD, 1);
        give(b, Items.PAPER, 1);
        Delivery.deliver(b, ALDEN, id);
        Delivery.deliver(b, MAREN, id);
        helper.assertValueEqual(b.getInventory().countItem(Items.PAPER), 0, "Maren takes it by hand as before");
        helper.succeed();
    }

    /** {@code or_giver} is checked like a giver, and needs one beside it. */
    @GameTest(template = "empty")
    public static void theSecondGiverIsValidated(GameTestHelper helper) {
        List<ValidationIssue> issues = new ArrayList<>();
        JsonElement json = JsonParser.parseString("""
                { "title": "T", "giver": "wren", "quests": [
                  { "id": "z/good", "title": "Good",
                    "tasks": [ { "type": "deliver", "item": "minecraft:cod", "giver": "alden", "or_giver": "wren" },
                               { "type": "talk", "giver": "alden", "or_giver": "wren" } ] },
                  { "id": "z/alone", "title": "Alone", "tasks": [ { "type": "deliver", "item": "minecraft:cod", "or_giver": "wren" } ] },
                  { "id": "z/same", "title": "Same", "tasks": [ { "type": "talk", "giver": "wren", "or_giver": "wren" } ] },
                  { "id": "z/ghost", "title": "Ghost", "tasks": [ { "type": "talk", "giver": "wren", "or_giver": "ghost" } ] } ] }
                """);
        QuestLine line = QuestLoader.parseLine(ResourceLocation.parse("test:z"), json,
                RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess()), issues).orElseThrow();
        var report = QuestValidator.validate(List.of(line), issues, List.of("wren", "alden")::contains);
        helper.assertTrue(report.issues().stream().noneMatch(i -> i.where().equals("z/good")), "good one is clean: " + report.issues());
        helper.assertTrue(report.has("z/alone", "or_giver needs a giver"), "needs a giver: " + report.issues());
        helper.assertTrue(report.has("z/same", "or_giver is the giver itself"), "the same one twice: " + report.issues());
        helper.assertTrue(report.has("z/ghost", "unknown giver 'ghost'"), "unknown one: " + report.issues());
        helper.succeed();
    }
}
