package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.DeliveryTask;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.CompleteResult;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Task;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.Quests;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;

public final class JournalCounter {
    private JournalCounter() {}

    public static boolean accept(ServerPlayer player, Quest quest) {
        return offers(player, quest) && QuestStates.accept(player, quest.id()) == AcceptResult.OK;
    }

    public static boolean offers(ServerPlayer player, Quest quest) {
        return quest.giver().filter(Givers::inJournal).isPresent() && !quest.hidden() && !quest.acceptedAtBlock()
                && QuestStates.offeredNow(player, quest);
    }

    public static boolean deliver(ServerPlayer player, Quest quest) {
        if (QuestStates.status(player, quest) != QuestStatus.ACTIVE)
            return false;
        if (Quests.book().isAlbumPage(quest))
            return showPage(player, quest);
        boolean moved = false;
        for (String giver : givers(quest))
            moved |= Delivery.deliver(player, giver, quest.id()).changed();
        return moved;
    }

    private static boolean showPage(ServerPlayer player, Quest page) {
        return page.giver().filter(Givers::inJournal).filter(giver -> Albums.toShow(player, giver).contains(page)).isPresent()
                && QuestStates.complete(player, page.id()) == CompleteResult.OK;
    }

    private static Set<String> givers(Quest quest) {
        Set<String> out = new LinkedHashSet<>();
        for (Task task : quest.tasks())
            if (task.def() instanceof DeliveryTask delivery) {
                delivery.giver().ifPresent(out::add);
                delivery.orGiver().ifPresent(out::add);
            }
        quest.giver().ifPresent(out::add);
        out.removeIf(giver -> !Givers.inJournal(giver));
        return out;
    }

    public static boolean ready(ServerPlayer player, Quest quest) {
        return quest.giver().filter(Givers::inJournal).isPresent()
                && QuestStates.areTasksDone(player.server, player.getUUID(), quest)
                && Together.missing(player.server, quest).isEmpty();
    }
}
