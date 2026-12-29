package dev.carb.frontierquests.client;

import dev.carb.frontierquests.api.QuestItemSources;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.view.JournalGivers;
import dev.carb.frontierquests.api.view.OfferChoices;
import dev.carb.frontierquests.api.view.QuestInfo;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.api.view.TaskInfo;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;

/**
 * What can be done from the journal's pages: which are offers to accept (of the givers who have no NPC,
 * {@link JournalGivers}, and the shared quests of a companion to join), which can be handed in to a giver of the journal,
 * and whether handing in would do anything now. Only for the buttons: the server decides again.
 */
final class JournalPages {
    private JournalPages() {}

    /** An offer the journal can accept: of a giver of the journal, or a companion's quest to join. */
    static boolean isOffer(QuestView view) {
        return view.dyn().status() == QuestStatus.OFFERED && !view.info().teaser()
                && (view.dyn().joinable() || view.info().giver().filter(ClientJournal.journalGivers()::has).isPresent());
    }

    /** The journal's quests with the answers of an open choice as one page, the choice's, in place of the first of them. */
    static List<QuestView> withChoices(List<QuestView> quests) {
        List<OfferChoices.Group> groups = OfferChoices.groups(quests);
        if (groups.isEmpty())
            return quests;
        List<QuestView> out = new ArrayList<>(quests.size());
        Set<String> placed = new HashSet<>();
        for (QuestView view : quests) {
            Optional<OfferChoices.Group> group = groups.stream().filter(g -> g.has(view.id())).findFirst();
            if (group.isEmpty())
                out.add(view);
            else if (placed.add(group.get().id()))
                out.add(group.get().page());
        }
        return out;
    }

    /** The open choice with this id, if the journal offers one. */
    static Optional<OfferChoices.Group> choice(String id) {
        return OfferChoices.groups(ClientJournal.quests()).stream().filter(group -> group.id().equals(id)).findFirst();
    }

    /** Whether the quest is closed on the journal, or has something to hand to one of its givers. */
    static boolean handedInHere(QuestView view) {
        if (view.dyn().status() != QuestStatus.ACTIVE || view.info().teaser())
            return false;
        JournalGivers givers = ClientJournal.journalGivers();
        if (view.info().giver().filter(givers::has).isPresent())
            return true;
        return view.info().tasks().stream().anyMatch(task -> takenHere(task, givers));
    }

    /** Whether something of it is handed over; without, the button only completes the quest. */
    static boolean hasDelivery(QuestView view) {
        return view.info().tasks().stream().anyMatch(task -> takenHere(task, ClientJournal.journalGivers()));
    }

    /** Whether handing in would do something now: only that is left, or the player carries something still asked for. */
    static boolean canHandIn(QuestView view) {
        var page = ClientJournal.album().page(view.id());
        if (page != null)
            return page.full();
        return isReady(view) || carriesSomething(view);
    }

    /** Every task is done: the button closes the quest, whether or not something was handed over. */
    static boolean isReady(QuestView view) {
        return ClientJournal.journalGivers().ready().contains(view.id());
    }

    private static boolean carriesSomething(QuestView view) {
        QuestInfo info = view.info();
        JournalGivers givers = ClientJournal.journalGivers();
        int shown = info.shownTasks(view.dyn());
        for (int i = 0; i < shown; i++) {
            TaskInfo task = info.tasks().get(i);
            long done = view.dyn().progress(i);
            if (done >= task.target())
                continue;
            if (takenHere(task, givers) && carriedFor(task) > (task.mode() == TaskInfo.DeliverMode.SHOWN ? done : 0))
                return true;
            if (info.sequence())    // the ones after it wait for their turn
                return false;
        }
        return false;
    }

    private static boolean takenHere(TaskInfo task, JournalGivers givers) {
        return task.kind() == TaskInfo.Kind.DELIVER && (givers.has(task.npc()) || givers.has(task.orNpc()));
    }

    /** What the player carries for the task; a delivery of another mod's kind cannot be told here: the button stays lit. */
    private static long carriedFor(TaskInfo task) {
        var player = Minecraft.getInstance().player;
        return player == null ? 0 : task.match().map(match -> QuestItemSources.count(player, match)).orElse(Long.MAX_VALUE);
    }
}
