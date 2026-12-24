package dev.carb.frontierquests.view;

import dev.carb.frontierquests.api.TownEvents;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.view.HappeningsView;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

final class HappeningsViews {
    private HappeningsViews() {}

    static HappeningsView of(ServerPlayer player, List<QuestView> journal) {
        QuestBook book = Quests.book();
        if (book.story().chapterCount() == 0)
            return HappeningsView.NONE;
        List<String> events = new ArrayList<>(), finds = new ArrayList<>();
        for (QuestView view : journal) {
            Quest quest = book.quest(view.id());
            if (quest == null || view.info().teaser())
                continue;
            if (quest.event() && view.dyn().status() == QuestStatus.ACTIVE)
                events.add(view.id());
            else if (isFind(quest) && !view.dyn().mission())
                finds.add(view.id());
        }
        List<HappeningsView.Event> calendar = TownEvents.upcoming(player.server).stream()
                .sorted(Comparator.comparingLong(HappeningsView.Event::day)).toList();
        return new HappeningsView(calendar, events, finds);
    }

    static boolean isFind(Quest quest) {
        return quest.hasStart() && quest.find() && !quest.event() && !quest.collection() && !quest.hidden() && !quest.fixed()
                && !quest.guide();
    }
}
