package dev.carb.frontierquests.gametest;

import com.google.gson.JsonParser;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.JournalCounter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The pack of examples/examplepack: it loads without a warning, and its own objectives work with the data pack alone. */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class ExamplePackGameTests {
    private static final String NAMESPACE = "examplepack", BOARD = "notice_board/";

    private static List<Quest> quests() {
        return Quests.book().lines().stream().filter(line -> line.id().getNamespace().equals(NAMESPACE))
                .flatMap(line -> line.quests().stream()).toList();
    }

    @GameTest(template = "empty")
    public static void loadsWithoutProblems(GameTestHelper helper) {
        List<Quest> quests = quests();
        helper.assertValueEqual(quests.size(), 8, "quests of the example");
        List<String> issues = Quests.book().report().issues().stream()
                .filter(issue -> issue.where().contains(NAMESPACE + ":")
                        || quests.stream().anyMatch(quest -> issue.where().startsWith(quest.id())))
                .map(Object::toString).toList();
        helper.assertTrue(issues.isEmpty(), "no error and no warning: " + issues);
        helper.succeed();
    }

    /** A translation whose quest was renamed would silently never show. */
    @GameTest(template = "empty")
    public static void translationsBelongToAQuest(GameTestHelper helper) {
        try (var in = ExamplePackGameTests.class.getResourceAsStream("/assets/examplepack/lang/it_it.json")) {
            var lang = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Quest quest : quests())
                helper.assertTrue(lang.has("quest.examplepack." + quest.id().replace('/', '.') + ".title"), quest.id() + " is translated");
            for (String key : lang.keySet())
                helper.assertTrue(key.startsWith("giver.") || key.startsWith("quest.examplepack.first_days.winter_plans.")
                        || quests().stream().anyMatch(quest -> key.startsWith("quest.examplepack." + quest.id().replace('/', '.') + ".")),
                        key + " belongs to a quest");
        } catch (IOException e) {
            throw new GameTestAssertException(e.toString());
        }
        helper.succeed();
    }

    /** An advancement runs a function, which fires the trigger of the quest and takes the advancement back. */
    @GameTest(template = "empty")
    public static void functionFiresTheTrigger(GameTestHelper helper) {
        withPlayer(helper, player -> {
            earn(helper, player, "tamed_animal");
            give(helper, player, BOARD + "a_friend");
            helper.assertValueEqual(QuestStates.status(player, BOARD + "a_friend"), QuestStatus.ACTIVE, "one tamed before does not count");
            earn(helper, player, "tamed_animal");
            done(helper, player, BOARD + "a_friend");
        });
    }

    /** The count is kept by the function, and starts when the quest is accepted. */
    @GameTest(template = "empty")
    public static void functionCounts(GameTestHelper helper) {
        withPlayer(helper, player -> {
            earn(helper, player, "bullseye");
            earn(helper, player, "bullseye");
            give(helper, player, BOARD + "sharp_eye");
            earn(helper, player, "bullseye");
            earn(helper, player, "bullseye");
            helper.assertValueEqual(QuestStates.status(player, BOARD + "sharp_eye"), QuestStatus.ACTIVE, "two are not enough");
            earn(helper, player, "bullseye");
            done(helper, player, BOARD + "sharp_eye");
        });
    }

    private static void withPlayer(GameTestHelper helper, Consumer<ServerPlayer> test) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        try {
            test.accept(player);
        } finally {
            player.server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    private static void give(GameTestHelper helper, ServerPlayer player, String quest) {
        QuestStates.give(player, quest, true);
        helper.assertValueEqual(QuestStates.status(player, quest), QuestStatus.ACTIVE, quest + " is under way");
    }

    /** The task is done; the journal's Complete button closes the quest. */
    private static void done(GameTestHelper helper, ServerPlayer player, String id) {
        Quest quest = Quests.book().quest(id);
        JournalCounter.deliver(player, quest);
        helper.assertValueEqual(QuestStates.status(player, id), QuestStatus.COMPLETED, id + " is closed");
    }

    /** Earns an advancement of the pack, which its own function must take back. */
    private static void earn(GameTestHelper helper, ServerPlayer player, String name) {
        AdvancementHolder advancement = player.server.getAdvancements()
                .get(ResourceLocation.fromNamespaceAndPath(NAMESPACE, "objectives/" + name));
        helper.assertTrue(advancement != null, name + " is loaded");
        for (String criterion : advancement.value().criteria().keySet())
            player.getAdvancements().award(advancement, criterion);
        helper.assertTrue(!player.getAdvancements().getOrStartProgress(advancement).isDone(), name + " can be earned again");
    }
}
