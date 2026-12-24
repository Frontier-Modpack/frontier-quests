package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.item.QuestJournalItem;
import dev.carb.frontierquests.net.JournalSync;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.api.task.JoinTask;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

final class Logins {
    private static final int FIRST_JOIN_DELAY = 200;
    private static final Map<UUID, Integer> arriving = new HashMap<>();

    private Logins() {}

    static void loggedIn(ServerPlayer player) {
        if (QuestProgress.get(player.server).hasJoined(player.getUUID()))
            onLogin(player);
        else
            arriving.put(player.getUUID(), player.server.getTickCount() + FIRST_JOIN_DELAY);
    }

    static void welcomeArrivals(MinecraftServer server, int tick) {
        if (arriving.isEmpty())
            return;
        var due = arriving.entrySet().iterator();
        while (due.hasNext()) {
            var entry = due.next();
            if (entry.getValue() > tick)
                continue;
            due.remove();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player != null)
                onLogin(player);
        }
    }

    static void welcomeNow(ServerPlayer player) {
        if (arriving.remove(player.getUUID()) != null)
            onLogin(player);
    }

    static void onLogin(ServerPlayer player) {
        MinecraftServer server = player.server;
        boolean first = QuestProgress.get(server).markJoined(player.getUUID());
        if (first) {
            EventTasks.hit(player, JoinTask.TYPE, def -> true, 1);
            for (ActiveTasks.Start start : RuntimeIndex.get(server).joinStarts())
                QuestStarts.startIfEligible(player, start);
            QuestJournalItem.giveFirst(player);
        }
        RewardGrants.grantUnclaimed(player);
        RewardGrants.grantHeld(player);
        QuestStarts.requirementStarts(player, RuntimeIndex.get(server).requirementStarts(), true);
        Albums.openPagesOfPiecesHeld(player);
        Settling.settleAll(player);
        JournalSync.markAll(server);
    }

    static void forget(UUID player) {
        arriving.remove(player);
    }

    static void clear() {
        arriving.clear();
    }
}
