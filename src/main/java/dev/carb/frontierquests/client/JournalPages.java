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

final class JournalPages {
    private JournalPages() {}

    static boolean isOffer(QuestView view) {
        return view.dyn().status() == QuestStatus.OFFERED && !view.info().teaser()
                && view.info().giver().filter(ClientJournal.journalGivers()::has).isPresent();
    }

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

    static Optional<OfferChoices.Group> choice(String id) {
        return OfferChoices.groups(ClientJournal.quests()).stream().filter(group -> group.id().equals(id)).findFirst();
    }

    static boolean handedInHere(QuestView view) {
        if (view.dyn().status() != QuestStatus.ACTIVE || view.info().teaser())
            return false;
        JournalGivers givers = ClientJournal.journalGivers();
        if (view.info().giver().filter(givers::has).isPresent())
            return true;
        return view.info().tasks().stream().anyMatch(task -> takenHere(task, givers));
    }

    static boolean hasDelivery(QuestView view) {
        return view.info().tasks().stream().anyMatch(task -> takenHere(task, ClientJournal.journalGivers()));
    }

    static boolean canHandIn(QuestView view) {
        var page = ClientJournal.album().page(view.id());
        if (page != null)
            return page.full();
        return isReady(view) || carriesSomething(view);
    }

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
            if (info.sequence())
                return false;
        }
        return false;
    }

    private static boolean takenHere(TaskInfo task, JournalGivers givers) {
        return task.kind() == TaskInfo.Kind.DELIVER && (givers.has(task.npc()) || givers.has(task.orNpc()));
    }

    private static long carriedFor(TaskInfo task) {
        var player = Minecraft.getInstance().player;
        return player == null ? 0 : task.match().map(match -> QuestItemSources.count(player, match)).orElse(Long.MAX_VALUE);
    }
}
