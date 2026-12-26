package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.quest.Gives;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.task.DeliverTask;
import dev.carb.frontierquests.api.task.TalkTask;
import dev.carb.frontierquests.progress.OwnerData;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestState;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.reward.Rewards;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * A quest item lost on the way: a {@code talk} task with {@code gives} handed the
 * player an item that a later {@code deliver} task of the same quest still waits for. If the player talks to that giver
 * again and has none of it left (pockets and hand-over storage), the giver hands over another. Nothing to save: the
 * missing item is the whole condition.
 */
final class LostGifts {
    private LostGifts() {}

    /** Gives again the first lost gift of this giver; the quest it belongs to, or empty if nothing was missing. */
    static Optional<Quest> giveAgain(ServerPlayer player, String giver) {
        ActiveTasks idx = RuntimeIndex.get(player.server);
        if (!idx.has(TalkTask.TYPE))
            return Optional.empty();
        for (ActiveTasks.Entry entry : idx.entries(TalkTask.TYPE, player.getUUID())) {
            if (!(entry.def() instanceof TalkTask talk) || !talk.answeredBy(player.server, giver))
                continue;
            Optional<Gives> gives = entry.quest().tasks().get(entry.task()).gives();
            if (gives.isEmpty() || !QuestStates.isTaskDone(player.server, entry.owner(), entry.quest(), entry.task()))
                continue;
            if (waitsFor(player, entry, gives.get())) {
                Rewards.giveTaskItem(player, entry.quest(), gives.get());
                return Optional.of(entry.quest());
            }
        }
        return Optional.empty();
    }

    /** Whether a later deliver task of the quest, open and not done, wants the gift and the player has none of it. */
    private static boolean waitsFor(ServerPlayer player, ActiveTasks.Entry entry, Gives gives) {
        ItemStack gift = gives.item().toStack(1);
        if (gift.isEmpty())
            return false;
        Quest quest = entry.quest();
        List<dev.carb.frontierquests.api.quest.Task> tasks = quest.tasks();
        for (int i = entry.task() + 1; i < tasks.size(); i++)
            if (tasks.get(i).def() instanceof DeliverTask deliver && deliver.matchingItems().matches(gift)
                    && QuestStates.taskOpen(player.server, entry.owner(), quest, i)
                    && !QuestStates.isTaskDone(player.server, entry.owner(), quest, i))
                return deliver.carried(player) == 0;
        return false;
    }

    /**
     * The open deliver tasks of the quests under way for which the player carries fewer items than they still ask.
     * Deliver tasks are in no index (nothing watches them), so the player's active quests are read: ask it on a click,
     * never every tick.
     */
    static List<DeliverTask> awaited(ServerPlayer player) {
        OwnerData owned = QuestProgress.get(player.server).owner(player.getUUID());
        if (owned == null)
            return List.of();
        List<DeliverTask> out = new ArrayList<>();
        for (Map.Entry<String, QuestState> entry : owned.quests().entrySet()) {
            Quest quest = entry.getValue().isActive() ? Quests.book().quest(entry.getKey()) : null;
            if (quest == null)
                continue;
            for (int i = 0; i < quest.tasks().size(); i++)
                if (quest.tasks().get(i).def() instanceof DeliverTask deliver
                        && QuestStates.taskOpen(player.server, player.getUUID(), quest, i)
                        && !QuestStates.isTaskDone(player.server, player.getUUID(), quest, i)
                        && deliver.carried(player) < deliver.count() - entry.getValue().progress(i))
                    out.add(deliver);
        }
        return out;
    }
}
