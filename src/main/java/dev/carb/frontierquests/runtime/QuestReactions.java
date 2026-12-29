package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.PooledDelivery;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.reward.Rewards;
import dev.carb.frontierquests.view.Pins;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * What follows a quest being accepted or completed: the notices, the pins, the rewards, and the other quests that
 * wait on it (state tasks that read it, quests it starts, {@code together} quests it may let go ahead).
 */
final class QuestReactions {
    private QuestReactions() {}

    static void accepted(ServerPlayer player, Quest quest, UUID owner) {
        if (!QuestStarts.quiet())
            Notices.accepted(player, quest);
        Pins.autoPin(player, quest);
        if (quest.guide())
            GuideQueue.taken(player, quest);
        // before settling: what it hands over may be what an item task asks for. Its items once per run: dropping the
        // quest and taking it again gives them no more
        Rewards.grantOnAccept(player, quest, QuestStates.takeAcceptItems(player.server, owner, quest));
        Settling.settle(player, owner, quest, false);
        // quests that only ask for this one to be taken (a quests task with "@active"): recompute them
        for (Quest watcher : Quests.book().watchers(quest.id()))
            if (watcher != quest)
                Settling.settle(player, owner, watcher, false);
        // quests that start once this one is taken (the pieces of a collection opened by taking it)
        QuestStarts.requirementStarts(player, RuntimeIndex.get(player.server).requirementStarts(quest.id()), true);
        if (quest.collection())     // a piece found opens its page of the Album, if it was not open yet
            Albums.pieceFound(player, quest);
        if (quest.together())
            Settling.settleTogether(player.server); // the last one on board: the others' copies may go ahead now
        GuideQueue.release(player, false);
    }

    /**
     * A task of the quest reached its target: the quests that start by themselves on one of its tasks
     * ({@code "<id>#n"} in their requires, the letters of the mail round after the mail bag) are given now, not at the
     * next login.
     */
    static void taskCompleted(ServerPlayer player, Quest quest) {
        QuestStarts.requirementStarts(player, RuntimeIndex.get(player.server).requirementStarts(quest.id()), false);
        GuideQueue.release(player, false);
    }

    static void completed(ServerPlayer player, Quest quest, UUID owner) {
        PooledDelivery.completed(player.server, quest, owner);
        Notices.completed(player, quest);
        Pins.unpin(player, quest);
        RewardGrants.grantCompleted(player, owner, quest);
        // quests that ask for this one: recompute them
        for (Quest watcher : Quests.book().watchers(quest.id()))
            Settling.settle(player, owner, watcher, false);
        // a join quest that asks for this one (the guide notes, one after the other): the player has joined, give it now
        for (ActiveTasks.Start start : RuntimeIndex.get(player.server).joinStarts())
            if (start.quest().requires().contains(quest.id()))
                QuestStarts.startIfEligible(player, start);
        QuestStarts.requirementStarts(player, RuntimeIndex.get(player.server).requirementStarts(quest.id()), false);
        GuideQueue.release(player, false);      // this one may have been the unread page
    }
}
