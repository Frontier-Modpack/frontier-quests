package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.PooledDelivery;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.reward.Rewards;
import dev.carb.frontierquests.view.Pins;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

final class QuestReactions {
    private QuestReactions() {}

    static void accepted(ServerPlayer player, Quest quest, UUID owner) {
        if (!QuestStarts.quiet())
            Notices.accepted(player, quest);
        Pins.autoPin(player, quest);
        Rewards.grantOnAccept(player, quest, QuestStates.takeAcceptItems(player.server, owner, quest));
        Settling.settle(player, owner, quest, false);
        for (Quest watcher : Quests.book().watchers(quest.id()))
            if (watcher != quest)
                Settling.settle(player, owner, watcher, false);
        QuestStarts.requirementStarts(player, RuntimeIndex.get(player.server).requirementStarts(quest.id()), true);
        if (quest.collection())
            Albums.pieceFound(player, quest);
        if (quest.together())
            Settling.settleTogether(player.server);
    }

    static void taskCompleted(ServerPlayer player, Quest quest) {
        QuestStarts.requirementStarts(player, RuntimeIndex.get(player.server).requirementStarts(quest.id()), false);
    }

    static void completed(ServerPlayer player, Quest quest, UUID owner) {
        PooledDelivery.completed(player.server, quest, owner);
        Notices.completed(player, quest);
        Pins.unpin(player, quest);
        RewardGrants.grantCompleted(player, owner, quest);
        for (Quest watcher : Quests.book().watchers(quest.id()))
            Settling.settle(player, owner, watcher, false);
        for (ActiveTasks.Start start : RuntimeIndex.get(player.server).joinStarts())
            if (start.quest().requires().contains(quest.id()))
                QuestStarts.startIfEligible(player, start);
        QuestStarts.requirementStarts(player, RuntimeIndex.get(player.server).requirementStarts(quest.id()), false);
    }
}
