package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.quest.GiveResult;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.progress.OwnerData;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.Quests;
import net.minecraft.server.level.ServerPlayer;

/**
 * The quests of the line named {@code guide} come one at a time: while a player has one active (unread), no other is
 * started for them, and the next one due starts as soon as it is completed. The order is that of the file.
 * <p>
 * A {@code requirements} start needs no memory, since what it waits for stays true. The moment of any other start (a
 * trigger, an action, a state) would be lost while the quest is held, so it is saved with the player's progress until
 * the quest can start. Only starts are limited: a quest given by a command or through the API is given at once.
 */
final class GuideQueue {
    private GuideQueue() {}

    /** The moment of a guide quest's start has come (its chance already rolled): keep it, and start what is due. */
    static void due(ServerPlayer player, Quest quest) {
        QuestStates.rememberDue(player.server, player.getUUID(), quest.id());
        release(player, false);
    }

    /**
     * Starts the first guide quest that is due, if the player has none unread. {@code quiet}: with no chat line and no
     * toast (at login); otherwise it is announced, whatever opened it.
     */
    static void release(ServerPlayer player, boolean quiet) {
        var guides = RuntimeIndex.get(player.server).guideStarts();
        if (guides.isEmpty() || unread(player))
            return;
        OwnerData data = QuestProgress.get(player.server).owner(player.getUUID());
        for (ActiveTasks.GuideStart guide : guides) {
            Quest quest = guide.quest();
            if (!guide.onRequirements() && (data == null || !data.dueGuides().contains(quest.id())))
                continue;
            boolean again = QuestStates.hasReceived(player, quest) && QuestStates.repeatDue(player, quest);
            if (!again && (QuestStates.hasReceived(player, quest) || QuestStates.state(player, quest) != null)
                    || !QuestStates.requirementsMet(player, quest))
                continue;
            boolean was = QuestStarts.quiet(quiet);
            try {
                if (QuestStates.give(player, quest.id(), again) == GiveResult.OK)
                    return;
            } finally {
                QuestStarts.quiet(was);
            }
        }
    }

    /** A guide quest was taken, however it came: its moment needs no keeping any more. */
    static void taken(ServerPlayer player, Quest quest) {
        QuestStates.forgetDue(player.server, player.getUUID(), quest.id());
    }

    private static boolean unread(ServerPlayer player) {
        OwnerData data = QuestProgress.get(player.server).owner(player.getUUID());
        if (data == null)
            return false;
        for (var entry : data.quests().entrySet()) {
            if (!entry.getValue().isActive())
                continue;
            Quest quest = Quests.book().quest(entry.getKey());
            if (quest != null && quest.guide())
                return true;
        }
        return false;
    }
}
