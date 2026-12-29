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

/**
 * Taking and handing in quests from the journal, for the givers who have no NPC ({@link Givers#inJournal}). The client
 * only asks: here it is decided again who the giver is, that the quest is offered or under way, and then the same accept
 * and deliver as at an NPC's window run. A quest of an NPC is never taken, handed in or closed here (a companion's
 * shared quest is joined from the journal through {@link Joining}).
 */
public final class JournalCounter {
    private JournalCounter() {}

    /** Accepts a quest a giver of the journal has in front for the player now. */
    public static boolean accept(ServerPlayer player, Quest quest) {
        return offers(player, quest) && QuestStates.accept(player, quest.id()) == AcceptResult.OK;
    }

    /** Whether the journal offers this quest to the player now: among the offers in front of its giver, never those waiting. */
    public static boolean offers(ServerPlayer player, Quest quest) {
        return quest.giver().filter(Givers::inJournal).isPresent() && !quest.hidden() && !quest.acceptedAtBlock()
                && QuestStates.offeredNow(player, quest);
    }

    /**
     * Hands in what the player has for the quest to the givers of the journal that deal with it, and closes it if its own
     * giver is one of them. Returns whether anything was handed in or closed.
     */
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

    /** A full page of the Album kept by a giver of the journal: shown to it, one page at a time. */
    private static boolean showPage(ServerPlayer player, Quest page) {
        return page.giver().filter(Givers::inJournal).filter(giver -> Albums.toShow(player, giver).contains(page)).isPresent()
                && QuestStates.complete(player, page.id()) == CompleteResult.OK;
    }

    /** The givers of the journal among those who close the quest or take something for it. */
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

    /** Whether only handing in is left for this quest under way of a giver of the journal. */
    public static boolean ready(ServerPlayer player, Quest quest) {
        return quest.giver().filter(Givers::inJournal).isPresent()
                && QuestStates.areTasksDone(player.server, player.getUUID(), quest)
                && Together.missing(player.server, quest).isEmpty();
    }
}
