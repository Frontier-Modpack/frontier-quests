package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.PooledDelivery;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.reward.Rewards;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Pays the rewards of completed quests: at completion, those of quests completed while the player was away, and those
 * held back for lack of room once there is room. What does not fit is remembered in the quest state.
 */
final class RewardGrants {
    private RewardGrants() {}

    /** The rewards of a quest the player has just completed, in front of them. */
    static void grantCompleted(ServerPlayer player, UUID owner, Quest quest) {
        long held = Rewards.grant(player, quest, QuestStates.paidRewards(player.server, owner, quest.id()));
        QuestStates.markClaimed(player.server, owner, quest.id());
        hold(player.server, owner, quest.id(), held);
    }

    /** Rewards of quests the player completed while offline. */
    static void grantUnclaimed(ServerPlayer player) {
        MinecraftServer server = player.server;
        for (String id : QuestStates.unclaimed(server, player.getUUID())) {
            Quest quest = Quests.book().quest(id);
            if (quest == null)
                continue;
            Notices.completedWhileAway(player, quest);
            long held = Rewards.grant(player, quest, QuestStates.paidRewards(server, player.getUUID(), id));
            QuestStates.markClaimed(server, player.getUUID(), id);
            hold(server, player.getUUID(), id, held);
        }
    }

    /** See {@link QuestRuntime#grantHeld}. */
    static void grantHeld(ServerPlayer player) {
        PooledDelivery.grantPending(player);
        MinecraftServer server = player.server;
        for (String id : QuestStates.withHeldRewards(server, player.getUUID())) {
            Quest quest = Quests.book().quest(id);
            long before = QuestStates.heldRewards(server, player.getUUID(), id);
            long after = Rewards.grantHeld(player, quest, before, QuestStates.paidRewards(server, player.getUUID(), id));
            if (after != before)
                QuestStates.setHeldRewards(server, player.getUUID(), id, after);
        }
    }

    /** Adds the rewards just held back to those still waiting from an earlier completion. */
    private static void hold(MinecraftServer server, UUID owner, String questId, long held) {
        if (held != 0)
            QuestStates.setHeldRewards(server, owner, questId, QuestStates.heldRewards(server, owner, questId) | held);
    }
}
