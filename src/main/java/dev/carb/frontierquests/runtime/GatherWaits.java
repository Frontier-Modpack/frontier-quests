package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.net.JournalPackets;
import dev.carb.frontierquests.net.Net;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * The "Waiting for ..." line of the HUD: who a player waits for at an {@code everyone} location, plus the waits set by
 * other code. A packet goes to a player only when their line changes. A player who steps into such a place while others
 * are still missing also reads one private line in chat, once for each time he walks in. In memory only: forgotten
 * at logout and when the server stops.
 */
final class GatherWaits {
    /** What each player was last told. */
    private static final Map<UUID, JournalPackets.GatherWait> sent = new HashMap<>();
    /**
     * Waits set by other code (another mod: a character gathering the players for a quest not taken yet), merged into those
     * of the {@code everyone} locations at every step and sent the same way, only when they change.
     */
    private static final Map<UUID, JournalPackets.GatherWait> external = new HashMap<>();
    /** The quest whose {@code everyone} place each player stood in at the last step, to tell him only when he walks in. */
    private static final Map<UUID, String> atPlace = new HashMap<>();

    private GatherWaits() {}

    /** See {@link QuestRuntime#setGatherWait}. */
    static void set(UUID player, @Nullable String quest, List<String> names) {
        if (quest == null || quest.isEmpty() || names.isEmpty()) external.remove(player);
        else external.put(player, new JournalPackets.GatherWait(quest, List.copyOf(names)));
    }

    /** Tells each player who they are waiting for ({@code waits}, then the external ones), only when that changes. */
    static void send(Collection<ServerPlayer> players, Map<UUID, JournalPackets.GatherWait> waits) {
        if (!waits.isEmpty() || !atPlace.isEmpty())
            for (ServerPlayer player : players)
                arrived(player, waits.get(player.getUUID()));
        external.forEach(waits::putIfAbsent);
        if (waits.isEmpty() && sent.isEmpty())
            return;
        for (ServerPlayer player : players) {
            JournalPackets.GatherWait wait = waits.get(player.getUUID());
            if (Objects.equals(wait, sent.get(player.getUUID())))
                continue;
            if (wait == null)
                sent.remove(player.getUUID());
            else
                sent.put(player.getUUID(), wait);
            Net.send(player, wait == null ? new JournalPackets.GatherWait("", List.of()) : wait);
        }
    }

    /** The chat line when the player has just entered a place where others are awaited ({@code wait} of the locations only). */
    private static void arrived(ServerPlayer player, @Nullable JournalPackets.GatherWait wait) {
        String quest = wait == null ? null : wait.quest();
        String before = quest == null ? atPlace.remove(player.getUUID()) : atPlace.put(player.getUUID(), quest);
        if (quest != null && !quest.equals(before))
            player.sendSystemMessage(Component.translatable("frontier_quests.message.gather_here", String.join(", ", wait.names())));
    }

    static void forget(UUID player) {
        atPlace.remove(player);
        sent.remove(player);
        external.remove(player);
    }

    static void clear() {
        atPlace.clear();
        sent.clear();
        external.clear();
    }
}
