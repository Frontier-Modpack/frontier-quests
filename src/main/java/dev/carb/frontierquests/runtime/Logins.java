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

/**
 * The login step: first-join quests and the journal, rewards waiting for the player, the {@code requirements} starts
 * and the state tasks. A first-time player gets it a little after logging in, not at once; who is still waiting is
 * kept in memory only, forgotten at logout (the wait starts over) and when the server stops.
 */
final class Logins {
    /** A first-time player gets the starting quests and the journal this long after logging in (ticks). */
    private static final int FIRST_JOIN_DELAY = 200;
    /** First-time players waiting for their starting quests, with the tick they are due. */
    private static final Map<UUID, Integer> arriving = new HashMap<>();

    private Logins() {}

    /** A player logged in: the login step now, or after the delay the first time. */
    static void loggedIn(ServerPlayer player) {
        // the first time, the starting quests wait a little: the player has just come out of the loading screen
        if (QuestProgress.get(player.server).hasJoined(player.getUUID()))
            onLogin(player);
        else
            arriving.put(player.getUUID(), player.server.getTickCount() + FIRST_JOIN_DELAY);
    }

    /** The first-time players whose wait is over get their first login now (called every {@link PeriodicStep#PERIOD}). */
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

    /** See {@link QuestRuntime#welcomeNow}. */
    static void welcomeNow(ServerPlayer player) {
        if (arriving.remove(player.getUUID()) != null)
            onLogin(player);
    }

    /** See {@link QuestRuntime#onLogin}. */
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
        GuideQueue.release(player, true);
        QuestStarts.requirementStarts(player, RuntimeIndex.get(server).requirementStarts(), true);
        Albums.openPagesOfPiecesHeld(player);      // pieces of a world from before the Album: their pages open
        Settling.settleAll(player);
        JournalSync.markAll(server); // one more on board: the journals say who a together quest waits for
    }

    static void forget(UUID player) {
        arriving.remove(player);
    }

    static void clear() {
        arriving.clear();
    }
}
