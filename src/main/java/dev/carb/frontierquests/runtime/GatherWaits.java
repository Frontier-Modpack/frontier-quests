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

final class GatherWaits {
    private static final Map<UUID, JournalPackets.GatherWait> sent = new HashMap<>();
    private static final Map<UUID, JournalPackets.GatherWait> external = new HashMap<>();
    private static final Map<UUID, String> atPlace = new HashMap<>();

    private GatherWaits() {}

    static void set(UUID player, @Nullable String quest, List<String> names) {
        if (quest == null || quest.isEmpty() || names.isEmpty()) external.remove(player);
        else external.put(player, new JournalPackets.GatherWait(quest, List.copyOf(names)));
    }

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
