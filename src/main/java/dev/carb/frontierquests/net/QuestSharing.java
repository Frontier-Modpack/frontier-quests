package dev.carb.frontierquests.net;

import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.progress.QuestState;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.view.JournalView;
import dev.carb.frontierquests.api.view.QuestView;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Sends a read-only, player-specific journal snapshot to the other players online. Server thread only. */
public final class QuestSharing {
    private static final long COOLDOWN_NANOS = 5_000_000_000L;
    private static final Map<UUID, Long> LAST_SHARE = new HashMap<>();
    private static LongSupplier clock = System::nanoTime;
    private static BiConsumer<ServerPlayer, JournalPackets.SharedQuest> transport =
            (recipient, packet) -> Net.send(recipient, packet);

    public enum Result { SENT, UNKNOWN_QUEST, NOT_RECEIVED, COOLDOWN, INVALID_PLAYER }

    private QuestSharing() {}

    /** Shares a quest the sender currently has in their journal, using their progress as the snapshot. */
    public static Result share(ServerPlayer sender, String questId) {
        if (sender == null || sender instanceof FakePlayer)
            return Result.INVALID_PLAYER;
        Quest quest = Quests.book().quest(questId);
        if (quest == null)
            return Result.UNKNOWN_QUEST;

        QuestState state = QuestStates.state(sender, quest);
        QuestStatus status = QuestStates.status(sender, quest);
        if (state == null || !(status == QuestStatus.ACTIVE || status == QuestStatus.COMPLETED
                || status == QuestStatus.OFFERED && state.isCompleted()))
            return Result.NOT_RECEIVED;

        // JournalView handles repeatable quests in their cooldown window: they remain COMPLETED in the journal.
        QuestView view = JournalView.of(sender).quests().stream()
                .filter(candidate -> candidate.id().equals(quest.id()))
                .findFirst().orElse(null);
        if (view == null || view.info().teaser())
            return Result.NOT_RECEIVED;

        Set<ServerPlayer> recipients = new LinkedHashSet<>(sender.server.getPlayerList().getPlayers());
        recipients.add(sender);
        List<ServerPlayer> onlineRecipients = recipients.stream()
                .filter(member -> !(member instanceof FakePlayer) && member.server == sender.server)
                .toList();

        long now = clock.getAsLong();
        Long previous = LAST_SHARE.get(sender.getUUID());
        if (previous != null && now - previous < COOLDOWN_NANOS)
            return Result.COOLDOWN;

        Component giverName = quest.giver().flatMap(Givers::get).map(giver -> giver.displayName())
                .orElse(Component.empty());
        JournalPackets.SharedQuest packet = new JournalPackets.SharedQuest(
                Component.literal(sender.getGameProfile().getName()), view, giverName);
        for (ServerPlayer recipient : onlineRecipients)
            transport.accept(recipient, packet);
        LAST_SHARE.put(sender.getUUID(), now);
        return Result.SENT;
    }

    public static void logout(UUID player) {
        LAST_SHARE.remove(player);
    }

    /** Clears transient rate-limit state when a server stops. */
    public static void reset() {
        LAST_SHARE.clear();
    }

    /** Test seam for deterministic cooldown/recipient tests. */
    public static void setTestHooks(LongSupplier testClock,
                                    BiConsumer<ServerPlayer, JournalPackets.SharedQuest> testTransport) {
        clock = testClock;
        transport = testTransport;
    }

    public static void clearTestHooks() {
        clock = System::nanoTime;
        transport = (recipient, packet) -> Net.send(recipient, packet);
        LAST_SHARE.clear();
    }
}
