package dev.carb.frontierquests.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import dev.carb.frontierquests.command.ProgressCode;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The {@code /fq} and {@code /quests} commands, run through the server's dispatcher. Fake players are not in the
 * player list, so they are targeted with {@code @s} from a source that is the fake player at permission 2.
 * Quests are the ones of test_states.json; every test uses its own players (random UUIDs).
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class CommandGameTests {
    private static final String P = "test_states/";
    private static final String COUNTER = "frontier_quests:test_cmd/count";

    private static ServerPlayer player(GameTestHelper helper, String name) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "cmd-" + name));
    }

    /** Admin at permission 2 whose {@code @s} is the target player. */
    private static CommandSourceStack admin(GameTestHelper helper, ServerPlayer target) {
        return helper.getLevel().getServer().createCommandSourceStack().withPermission(2).withEntity(target);
    }

    private static int run(GameTestHelper helper, CommandSourceStack source, String command) {
        try {
            return helper.getLevel().getServer().getCommands().getDispatcher().execute(command, source);
        } catch (CommandSyntaxException e) {
            throw new GameTestAssertException("command failed: " + command + " (" + e.getMessage() + ")");
        }
    }


    private static void assertStatus(GameTestHelper helper, ServerPlayer p, String quest, QuestStatus expected) {
        helper.assertValueEqual(QuestStates.status(p, P + quest), expected, quest + " for " + p.getGameProfile().getName());
    }

    /** give, accept, status, complete: the admin commands change the state the engine reports. */
    @GameTest(template = "empty")
    public static void adminGiveAcceptComplete(GameTestHelper helper) {
        ServerPlayer p = player(helper, "flow");
        {
            CommandSourceStack admin = admin(helper, p);
            helper.assertValueEqual(run(helper, admin, "fq give @s \"" + P + "a\""), 1, "give a");
            assertStatus(helper, p, "a", QuestStatus.ACTIVE);
            helper.assertValueEqual(run(helper, admin, "fq give @s \"" + P + "a\""), 1, "give a again (forced: restarted)");
            helper.assertValueEqual(run(helper, admin, "fq status @s \"" + P + "a\""), 1, "status a");
            helper.assertValueEqual(run(helper, admin, "fq complete @s \"" + P + "a\""), 1, "complete a");
            assertStatus(helper, p, "a", QuestStatus.COMPLETED);
            helper.assertValueEqual(run(helper, admin, "fq complete @s \"" + P + "a\""), 0, "complete a again");
            // b needs a: not offered yet, so accept is refused; once a is done it is offered and accepted
            helper.assertValueEqual(run(helper, admin, "fq accept @s \"" + P + "b\""), 1, "accept b");
            assertStatus(helper, p, "b", QuestStatus.ACTIVE);
        }
        helper.succeed();
    }

    /** reset forgets the quest: it is no longer ACTIVE or COMPLETED, and a reset of nothing is refused. */
    @GameTest(template = "empty")
    public static void adminResetForgetsQuest(GameTestHelper helper) {
        ServerPlayer p = player(helper, "reset");
        {
            CommandSourceStack admin = admin(helper, p);
            run(helper, admin, "fq give @s \"" + P + "optional\"");
            helper.assertValueEqual(run(helper, admin, "fq reset @s \"" + P + "optional\""), 1, "reset optional");
            helper.assertTrue(QuestStates.status(p, P + "optional") != QuestStatus.ACTIVE, "reset left it ACTIVE");
            assertStatus(helper, p, "optional", QuestStatus.OFFERED);
            helper.assertValueEqual(run(helper, admin, "fq reset @s \"" + P + "optional\""), 0, "reset nothing stored");

            run(helper, admin, "fq complete @s \"" + P + "a\"");
            helper.assertTrue(FrontierQuestsApi.get().isCompleted(p, P + "a"), "a should be completed");
            run(helper, admin, "fq reset @s \"" + P + "a\"");
            helper.assertTrue(!FrontierQuestsApi.get().isCompleted(p, P + "a"), "reset kept the completion");
            assertStatus(helper, p, "a", QuestStatus.OFFERED);
        }
        helper.succeed();
    }

    /** counter set moves the global counter that the API reads; counter get reports it. */
    @GameTest(template = "empty")
    public static void adminCounterSetAndGet(GameTestHelper helper) {
        CommandSourceStack admin = admin(helper, player(helper, "counter"));
        helper.assertValueEqual(run(helper, admin, "fq counter set " + COUNTER + " 7"), 1, "counter set");
        helper.assertValueEqual(FrontierQuestsApi.get().counter(COUNTER), 7L, "counter value");
        helper.assertValueEqual(run(helper, admin, "fq counter get " + COUNTER), 1, "counter get");
        run(helper, admin, "fq counter set " + COUNTER + " 0");
        helper.succeed();
    }

    /** validate runs on the loaded book; list finds the quests of a giver, and an unknown giver or quest fails. */
    @GameTest(template = "empty")
    public static void adminValidateAndList(GameTestHelper helper) {
        CommandSourceStack admin = admin(helper, player(helper, "list"));
        run(helper, admin, "fq validate");
        helper.assertTrue(run(helper, admin, "fq list") > 0, "fq list lists nothing");
        helper.assertTrue(run(helper, admin, "fq list test_state_npc") > 0, "no quests for test_state_npc");
        helper.assertValueEqual(run(helper, admin, "fq list no_such_giver"), 0, "unknown giver");
        ServerPlayer p = player(helper, "unknown");
        helper.assertValueEqual(run(helper, admin(helper, p), "fq give @s \"" + P + "nope\""), 0, "unknown quest give");
        helper.assertValueEqual(run(helper, admin(helper, p), "fq status @s \"" + P + "nope\""), 0, "unknown quest status");
        helper.succeed();
    }

    /** /quests lists the caller's active quests, and /quests abandon refuses a main quest but drops an optional one. */
    @GameTest(template = "empty")
    public static void playerQuestsAndAbandon(GameTestHelper helper) {
        ServerPlayer p = player(helper, "mine");
        {
            CommandSourceStack mine = p.createCommandSourceStack();
            helper.assertValueEqual(run(helper, mine, "quests"), 0, "no active quests yet");
            CommandSourceStack admin = admin(helper, p);
            run(helper, admin, "fq give @s \"" + P + "main_q\"");
            run(helper, admin, "fq give @s \"" + P + "optional\"");
            helper.assertValueEqual(run(helper, mine, "quests"), 2, "two active quests");

            helper.assertValueEqual(run(helper, mine, "quests abandon \"" + P + "main_q\""), 0, "main quest refused");
            assertStatus(helper, p, "main_q", QuestStatus.ACTIVE);

            helper.assertValueEqual(run(helper, mine, "quests abandon \"" + P + "optional\""), 1, "optional dropped");
            assertStatus(helper, p, "optional", QuestStatus.OFFERED);
            helper.assertValueEqual(run(helper, mine, "quests abandon \"" + P + "optional\""), 0, "not active any more");
            helper.assertValueEqual(run(helper, mine, "quests"), 1, "one active quest left");
        }
        helper.succeed();
    }

    /** Admin commands need permission 2: a player at permission 0 cannot give a quest. */
    @GameTest(template = "empty")
    public static void adminCommandsNeedOp(GameTestHelper helper) {
        ServerPlayer p = player(helper, "nop");
        {
            CommandSourceStack plain = p.createCommandSourceStack().withPermission(0);
            try {
                helper.getLevel().getServer().getCommands().getDispatcher().execute("fq give @s \"" + P + "a\"", plain);
                throw new GameTestAssertException("a player without op ran /fq");
            } catch (CommandSyntaxException expected) {
                // refused by the permission check: the command does not exist for this source
            }
            assertStatus(helper, p, "a", QuestStatus.OFFERED);
        }
        helper.succeed();
    }

    /** The fingerprint of a fixed list is a known value: whoever reads the code outside the game works it out the same way. */
    @GameTest(template = "empty")
    public static void progressCodeFingerprintMatchesPython(GameTestHelper helper) {
        helper.assertValueEqual(ProgressCode.fingerprint(java.util.List.of("d", "a", "b/c")), "7e646e19", "fingerprint of a, b/c, d");
        helper.succeed();
    }

    /** encode then decode keeps every state, the steps, the day and the name; a code of another list or a broken one is refused. */
    @GameTest(template = "empty")
    public static void progressCodeRoundTrip(GameTestHelper helper) {
        java.util.List<String> ids = java.util.List.of("m/e", "a/b", "z", "c/d", "q", "w/1");
        java.util.Map<String, ProgressCode.Entry> by = java.util.Map.of(
                "a/b", new ProgressCode.Entry(ProgressCode.DONE, 0), "c/d", new ProgressCode.Entry(ProgressCode.ACTIVE, 3),
                "m/e", new ProgressCode.Entry(ProgressCode.OFFERED, 0), "q", new ProgressCode.Entry(ProgressCode.ACTIVE, 255));
        String code = ProgressCode.encode(ids, id -> by.getOrDefault(id, ProgressCode.Entry.NONE), "Zoë", 1234567);
        helper.assertTrue(code.startsWith("FQ1-" + ProgressCode.fingerprint(ids) + "-"), "prefix and fingerprint: " + code);
        ProgressCode.Decoded d = ProgressCode.decode(code, ids);
        helper.assertTrue(d != null, "decode failed");
        helper.assertValueEqual(d.name(), "Zoë", "name");
        helper.assertValueEqual(d.day(), 1234567L, "day");
        for (String id : ids)
            helper.assertValueEqual(d.entries().get(id), by.getOrDefault(id, ProgressCode.Entry.NONE), id);
        helper.assertTrue(ProgressCode.decode(code, java.util.List.of("a/b", "other")) == null, "another list was accepted");
        helper.assertTrue(ProgressCode.decode("FQ1-00000000-abc", ids) == null, "a broken code was accepted");
        helper.succeed();
    }

    /** /fq code (any player) encodes the engine's states: done, active with its step, offered; /fq code <player> is for admins. */
    @GameTest(template = "empty")
    public static void progressCodeCommand(GameTestHelper helper) {
        ServerPlayer p = player(helper, "code");
        CommandSourceStack admin = admin(helper, p);
        run(helper, admin, "fq complete @s \"" + P + "a\"");
        run(helper, admin, "fq give @s \"" + P + "b\"");
        helper.assertValueEqual(run(helper, p.createCommandSourceStack(), "fq code"), 1, "fq code by the player");
        helper.assertValueEqual(run(helper, admin, "fq code @s"), 1, "fq code of a player by an admin");
        try {
            helper.getLevel().getServer().getCommands().getDispatcher().execute("fq code @s", p.createCommandSourceStack());
            throw new GameTestAssertException("a player read the code of another one");
        } catch (CommandSyntaxException expected) {
            // refused: the player argument is for admins
        }
        ProgressCode.Decoded d = ProgressCode.decode(ProgressCode.of(p, 5), ProgressCode.sortedIds());
        helper.assertTrue(d != null, "decode failed");
        helper.assertValueEqual(d.name(), p.getGameProfile().getName(), "name");
        helper.assertValueEqual(d.day(), 5L, "day");
        helper.assertValueEqual(d.entries().get(P + "a").state(), ProgressCode.DONE, "a done");
        helper.assertValueEqual(d.entries().get(P + "b").state(), ProgressCode.ACTIVE, "b active");
        helper.assertValueEqual(d.entries().get(P + "b").step(), 0, "b at its first task");
        helper.assertValueEqual(d.entries().get(P + "c").state(), ProgressCode.LOCKED, "c needs b: locked");
        helper.assertValueEqual(d.entries().get(P + "optional").state(), ProgressCode.OFFERED, "optional offered");
        helper.succeed();
    }
}
