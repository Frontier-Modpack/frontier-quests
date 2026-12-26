package dev.carb.frontierquests.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.quest.QuestLoader;
import dev.carb.frontierquests.quest.QuestValidator;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.runtime.QuestRuntime;
import dev.carb.frontierquests.view.JournalView;
import dev.carb.frontierquests.api.view.QuestView;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import dev.carb.frontierquests.api.quest.AcceptResult;

/**
 * The {@code requirements} start: opening the collection starts its pieces
 * together, already under way; a piece with one more requirement starts only once that one is done.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class RequirementsStartGameTests {
    private static final String DRAWER = "collections/test_drawer", PLAIN = "collections/test_drawer_plain",
            EXTRA = "collections/test_drawer_extra", KEY = "collections/test_drawer_key";

    @Nullable
    private static QuestView view(ServerPlayer player, String id) {
        for (QuestView view : JournalView.of(player).quests())
            if (view.id().equals(id))
                return view;
        return null;
    }

    @GameTest(template = "empty", batch = "frontier_quests_requirements_start")
    public static void piecesStartWhenTheDrawerOpens(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);   // an op in creative edits the book and sees every quest in full
        try {
            h.assertValueEqual(QuestStates.status(p, PLAIN), QuestStatus.LOCKED, "a piece waits for its drawer");
            h.assertTrue(QuestStates.offered(p, "test_drawer_npc").stream().noneMatch(q -> q.id().equals(PLAIN) || q.id().equals(EXTRA)),
                    "the pieces are never offered");

            h.assertValueEqual(QuestStates.status(p, DRAWER), QuestStatus.LOCKED, "nobody offers the drawer (the Album)");
            h.assertValueEqual(QuestStates.give(p, DRAWER), dev.carb.frontierquests.api.quest.GiveResult.OK, "the drawer is opened");
            h.assertValueEqual(QuestStates.status(p, PLAIN), QuestStatus.ACTIVE, "the piece starts with the drawer");
            h.assertValueEqual(QuestStates.status(p, EXTRA), QuestStatus.LOCKED, "the piece with one more requirement waits");
            QuestView waiting = view(p, EXTRA);
            h.assertTrue(waiting != null && waiting.info().teaser(), "the waiting piece is greyed in the album");

            QuestRuntime.tick(p.server, List.of(p), 100);   // the rare sweep does not give it early either
            h.assertValueEqual(QuestStates.status(p, EXTRA), QuestStatus.LOCKED, "still waiting after the sweep");

            QuestStates.complete(p, KEY);
            h.assertValueEqual(QuestStates.status(p, EXTRA), QuestStatus.ACTIVE, "it starts once its requirement is done");
            QuestView started = view(p, EXTRA);
            h.assertTrue(started != null && !started.info().teaser(), "and is a full page now");
            h.assertTrue(QuestStates.hasReceived(p, dev.carb.frontierquests.quest.Quests.book().quest(PLAIN)), "received once");
        } finally {
            p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }

    /** A requirements start needs requirements, and is never a task. */
    @GameTest(template = "empty", batch = "frontier_quests_requirements_start")
    public static void requirementsStartIsValidated(GameTestHelper h) {
        List<ValidationIssue> issues = new ArrayList<>();
        JsonElement json = JsonParser.parseString("""
                { "title": "T", "giver": "g", "quests": [
                  { "id": "x/base", "title": "Base", "tasks": [ { "type": "checkmark" } ] },
                  { "id": "x/good", "title": "Good", "requires": ["x/base@active"],
                    "start": [ { "type": "requirements" } ], "tasks": [ { "type": "checkmark" } ] },
                  { "id": "x/none", "title": "None", "start": [ { "type": "requirements" } ], "tasks": [ { "type": "checkmark" } ] },
                  { "id": "x/task", "title": "Task", "tasks": [ { "type": "requirements" } ] } ] }
                """);
        QuestLine line = QuestLoader.parseLine(ResourceLocation.parse("test:x"), json,
                RegistryOps.create(JsonOps.INSTANCE, h.getLevel().registryAccess()), issues).orElseThrow();
        h.assertTrue(issues.isEmpty(), "parsed without issues: " + issues);
        var report = QuestValidator.validate(List.of(line), issues, null);
        h.assertTrue(report.has("x/none", "would start for everybody"), "a start without requirements: " + report.issues());
        h.assertTrue(report.has("x/task", "is a start trigger, not a task"), "used as a task: " + report.issues());
        h.assertTrue(report.issues().stream().noneMatch(i -> i.where().equals("x/good")), "the good one is clean: " + report.issues());
        h.succeed();
    }
}
