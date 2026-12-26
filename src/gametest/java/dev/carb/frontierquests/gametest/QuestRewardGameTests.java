package dev.carb.frontierquests.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.QuestLine;
import dev.carb.frontierquests.quest.QuestLoader;
import dev.carb.frontierquests.quest.QuestValidator;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.api.quest.ValidationReport;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The {@code quest} reward: completing a quest starts another one for the completer at once (ACTIVE, its
 * {@code on_accept} given), and does nothing when that one is already active or completed. Quests are in
 * test_chain.json; every test uses fresh players, so the states do not meet.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class QuestRewardGameTests {
    private static final String C = "test_chain/";

    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "qr-" + name));
        p.setPos(helper.absoluteVec(new Vec3(1, 2, 1)));
        return p;
    }


    private static int count(ServerPlayer p, net.minecraft.world.item.Item item) {
        return p.getInventory().countItem(item);
    }

    private static DynamicOps<JsonElement> ops(GameTestHelper helper) {
        return RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess());
    }

    /** Completing a quest with a quest reward starts the target at once, and its on_accept goes to the completer. */
    @GameTest(template = "empty")
    public static void rewardStartsTheQuest(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            helper.assertValueEqual(QuestStates.accept(a, C + "hands_on"), AcceptResult.OK, "accept hands_on");
            helper.assertValueEqual(count(a, Items.DIAMOND), 0, "nothing before");
            helper.assertValueEqual(QuestStates.complete(a, C + "hands_on"), CompleteResult.OK, "complete hands_on");
            helper.assertValueEqual(QuestStates.status(a, C + "next"), QuestStatus.ACTIVE, "next is active right away");
            helper.assertValueEqual(count(a, Items.DIAMOND), 2, "on_accept of next given once");
        }
        helper.succeed();
    }

    /** Already ACTIVE: nothing happens, the on_accept is not given again. */
    @GameTest(template = "empty")
    public static void rewardDoesNothingWhenActive(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            helper.assertValueEqual(QuestStates.accept(a, C + "next"), AcceptResult.OK, "accept next");
            helper.assertValueEqual(count(a, Items.DIAMOND), 2, "on_accept on accept");
            helper.assertValueEqual(QuestStates.accept(a, C + "hands_over_active"), AcceptResult.OK, "accept hands_over_active");
            helper.assertValueEqual(QuestStates.complete(a, C + "hands_over_active"), CompleteResult.OK, "complete");
            helper.assertValueEqual(QuestStates.status(a, C + "next"), QuestStatus.ACTIVE, "still active");
            helper.assertValueEqual(count(a, Items.DIAMOND), 2, "no second on_accept");
        }
        helper.succeed();
    }

    /** Already COMPLETED: nothing happens, the quest does not come back. */
    @GameTest(template = "empty")
    public static void rewardDoesNothingWhenCompleted(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        {
            helper.assertValueEqual(QuestStates.complete(a, C + "finished"), CompleteResult.OK, "finish first");
            helper.assertValueEqual(QuestStates.status(a, C + "finished"), QuestStatus.COMPLETED, "finished");
            helper.assertValueEqual(QuestStates.accept(a, C + "hands_over_done"), AcceptResult.OK, "accept hands_over_done");
            helper.assertValueEqual(QuestStates.complete(a, C + "hands_over_done"), CompleteResult.OK, "complete");
            helper.assertValueEqual(QuestStates.status(a, C + "finished"), QuestStatus.COMPLETED, "still completed, not active");
        }
        helper.succeed();
    }

    /** The validator finds a quest reward that points to no quest, and accepts one that exists. */
    @GameTest(template = "empty")
    public static void validatorChecksTheTarget(GameTestHelper helper) {
        List<ValidationIssue> issues = new ArrayList<>();
        JsonElement json = JsonParser.parseString("""
                { "title": "T", "giver": "x_npc", "quests": [
                  { "id": "x/one", "title": "One", "tasks": [ { "type": "checkmark" } ],
                    "rewards": [ { "type": "quest", "id": "x/missing" } ] },
                  { "id": "x/two", "title": "Two", "tasks": [ { "type": "checkmark" } ],
                    "rewards": [ { "type": "quest", "id": "x/one" } ] } ] }
                """);
        QuestLine line = QuestLoader.parseLine(ResourceLocation.parse("test:x"), json, ops(helper), issues).orElseThrow();
        helper.assertTrue(issues.isEmpty(), "parsed without issues: " + issues);
        ValidationReport report = QuestValidator.validate(List.of(line), issues, null);
        helper.assertTrue(report.has("x/one", "points to unknown quest 'x/missing'"), "unknown target reported: " + report.issues());
        helper.assertTrue(report.issues().stream().noneMatch(i -> i.where().equals("x/two")), "existing target is clean: " + report.issues());
        helper.succeed();
    }
}
