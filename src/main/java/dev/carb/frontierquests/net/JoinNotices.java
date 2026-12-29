package dev.carb.frontierquests.net;

import dev.carb.frontierquests.api.quest.ColonyMember;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.runtime.Joining;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Tells the players online that a shared quest has just become one they can join: somebody is the first to take it.
 * One toast, in place of the "New quest" toast the same quest may bring in the same tick.
 */
final class JoinNotices {
    private JoinNotices() {}

    static void onAccepted(MinecraftServer server, UUID taker, Quest quest) {
        if (!quest.together())
            return;
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            if (other.getUUID().equals(taker) || !Net.canReceive(other))
                continue;
            List<ColonyMember> companions = Joining.companions(other, quest);
            // only the first taker is news: with another companion on it already, the player could join before
            if (companions.size() != 1 || !companions.get(0).id().equals(taker))
                continue;
            OfferedToasts.replace(other.getUUID(), quest);
            QuestNet.joinToast(other, companions.get(0).name(), quest);
        }
    }
}
