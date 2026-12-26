package dev.carb.frontierquests.net;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import io.netty.buffer.Unpooled;

/** Routing to the players online, acceptance checks, per-player rate limits and progress snapshots for chat sharing. */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class QuestSharingGameTests {
    private static final String STATES = "test_states/";

    private record Delivery(ServerPlayer player, JournalPackets.SharedQuest packet) {}

    private static ServerPlayer player(GameTestHelper helper, String name) {
        return helper.makeMockServerPlayerInLevel();
    }

    private static Quest quest(String id) {
        Quest quest = Quests.book().quest(id);
        if (quest == null) throw new GameTestAssertException("quest did not load: " + id);
        return quest;
    }

    @GameTest(template = "empty")
    public static void sharesAcceptedQuestToThePlayersOnlineAndRateLimitsPerSender(GameTestHelper helper) {
        ServerPlayer a = player(helper, "a");
        ServerPlayer b = player(helper, "b");
        AtomicLong now = new AtomicLong(100);
        List<Delivery> deliveries = new ArrayList<>();
        QuestSharing.setTestHooks(now::get, (to, packet) -> deliveries.add(new Delivery(to, packet)));
        try {
            String id = STATES + "optional";
            Quest optional = quest(id);
            helper.assertValueEqual(QuestSharing.share(a, "test_states/nope"), QuestSharing.Result.UNKNOWN_QUEST,
                    "unknown quest rejected");
            helper.assertValueEqual(QuestSharing.share(a, STATES + "b"), QuestSharing.Result.NOT_RECEIVED,
                    "locked quest cannot be shared");
            helper.assertValueEqual(QuestSharing.share(a, id), QuestSharing.Result.NOT_RECEIVED,
                    "offered quest cannot be shared");

            helper.assertTrue(QuestStates.accept(a, id).name().equals("OK"), "sender accepts quest");
            helper.assertTrue(QuestStates.setProgress(a.server, a.getUUID(), optional, 0, 3), "set visible progress");
            helper.assertValueEqual(QuestSharing.share(a, id), QuestSharing.Result.SENT,
                    "accepted quest shared");
            helper.assertTrue(deliveries.stream().anyMatch(delivery -> delivery.player() == a)
                    && deliveries.stream().anyMatch(delivery -> delivery.player() == b), "sender and another online player receive the share");
            JournalPackets.SharedQuest packet = deliveries.get(0).packet();
            helper.assertValueEqual(packet.sender().getString(), a.getGameProfile().getName(), "payload identifies sender");
            helper.assertValueEqual(packet.view().id(), id, "payload contains the selected quest snapshot");
            helper.assertValueEqual(packet.view().dyn().progress(0), 3L, "snapshot uses current progress");

            // The cooldown belongs to the sender; another player can share at once (their own quest).
            helper.assertTrue(QuestStates.accept(b, id).name().equals("OK"), "b accepts her own");
            helper.assertValueEqual(QuestSharing.share(b, id), QuestSharing.Result.SENT,
                    "cooldown is per player");
            helper.assertValueEqual(QuestSharing.share(a, id), QuestSharing.Result.COOLDOWN,
                    "repeat share is rate limited");
            now.set(100 + 5_000_000_000L - 1);
            helper.assertValueEqual(QuestSharing.share(a, id), QuestSharing.Result.COOLDOWN,
                    "cooldown lasts until five full seconds");
            now.incrementAndGet();
            helper.assertValueEqual(QuestSharing.share(a, id), QuestSharing.Result.SENT,
                    "share is allowed at the exact five-second boundary");

            QuestStates.abandon(a, id);
            helper.assertValueEqual(QuestSharing.share(a, id), QuestSharing.Result.NOT_RECEIVED,
                    "abandoned quest is no longer shareable");
            helper.succeed();
        } finally {
            QuestSharing.clearTestHooks();
            a.server.getPlayerList().remove(a);
            b.server.getPlayerList().remove(b);
        }
    }

    @GameTest(template = "empty")
    public static void personalShareCarriesSendersProgressAndPayloadRoundTrips(GameTestHelper helper) {
        ServerPlayer sender = player(helper, "personal");
        ServerPlayer other = player(helper, "other");
        List<Delivery> deliveries = new ArrayList<>();
        QuestSharing.setTestHooks(() -> 50L, (to, packet) -> deliveries.add(new Delivery(to, packet)));
        try {
            String id = "test_sharing/personal_progress";
            Quest personal = quest(id);
            helper.assertTrue(QuestStates.accept(sender, id).name().equals("OK"), "quest accepted");
            helper.assertTrue(QuestStates.setProgress(sender.server, sender.getUUID(), personal, 0, 2),
                    "progress stored under the sender's UUID");
            helper.assertTrue(QuestStates.state(other, personal) == null,
                    "the other player does not own the sender's quest");
            helper.assertValueEqual(QuestSharing.share(sender, id), QuestSharing.Result.SENT,
                    "the quest may be shared");
            helper.assertTrue(deliveries.stream().anyMatch(delivery -> delivery.player() == other), "the other player receives the snapshot");
            JournalPackets.SharedQuest packet = deliveries.get(0).packet();
            helper.assertValueEqual(packet.view().dyn().progress(0), 2L, "snapshot keeps sender's personal progress");

            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), sender.server.registryAccess());
            JournalPackets.SharedQuest.CODEC.encode(buf, packet);
            JournalPackets.SharedQuest decoded = JournalPackets.SharedQuest.CODEC.decode(buf);
            helper.assertValueEqual(decoded.sender().getString(), packet.sender().getString(), "sender codec round trip");
            helper.assertValueEqual(decoded.view().id(), packet.view().id(), "quest codec round trip");
            helper.assertValueEqual(decoded.view().dyn().progress(0), 2L, "progress codec round trip");
            helper.assertValueEqual(decoded.giverName(), packet.giverName(), "giver codec round trip");
            FriendlyByteBuf actionBuf = new FriendlyByteBuf(Unpooled.buffer());
            JournalPackets.Action.CODEC.encode(actionBuf, new JournalPackets.Action(JournalPackets.ActionKind.SHARE, id));
            JournalPackets.Action action = JournalPackets.Action.CODEC.decode(actionBuf);
            helper.assertValueEqual(action.kind(), JournalPackets.ActionKind.SHARE, "share action codec round trip");
            helper.succeed();
        } finally {
            QuestSharing.clearTestHooks();
            sender.server.getPlayerList().remove(sender);
            other.server.getPlayerList().remove(other);
        }
    }
}
