package dev.carb.frontierquests.view;

import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.api.view.TradesView;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.progress.StoryProgress;
import dev.carb.frontierquests.progress.TradeSteps;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.story.StoryIndex;
import dev.carb.frontierquests.trade.Trade;
import dev.carb.frontierquests.trade.TradeIndex;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;

/**
 * Builds the trades of a player's journal. A trade shows once the story has opened
 * its giver and the player has met them, or as soon as the player has a quest of it
 * (an account of long standing is not enough: until then it stands with the other work); its next step is worked
 * out by {@link TradeSteps}.
 */
final class TradesViews {
    private TradesViews() {}

    /** {@code journal}: the quests of his journal; {@code statuses}: the status of every quest of the book for him. */
    static TradesView of(ServerPlayer player, List<QuestView> journal, Map<Quest, QuestStatus> statuses) {
        QuestBook book = Quests.book();
        TradeIndex index = book.trades();
        if (index.trades().isEmpty())
            return TradesView.NONE;
        Map<Trade, List<String>> had = new HashMap<>();
        for (QuestView view : journal) {
            Trade trade = index.tradeOf(view.id());
            if (trade != null && !view.dyn().joinable())      // one to join opens no trade: it is not the player's yet
                had.computeIfAbsent(trade, t -> new ArrayList<>()).add(view.id());
        }
        TradeSteps steps = new TradeSteps(player, statuses);
        List<TradesView.Entry> out = new ArrayList<>();
        for (Trade trade : index.trades()) {
            List<String> quests = had.getOrDefault(trade, List.of());
            List<String> freight = quests.stream().filter(trade.freight()::contains).toList();
            List<String> own = quests.stream().filter(id -> !freight.contains(id)).toList();
            if (!own.isEmpty() || opened(player, book.story(), trade.giver()))
                out.add(new TradesView.Entry(trade.id(), trade.nameKey(), trade.name(), face(player, book, trade, own),
                        grade(player, book, trade), quests, freight, steps.of(index.stepsOf(trade))));
        }
        return new TradesView(out);
    }

    /**
     * Whose face the trade shows: its giver once met; before that, whoever gave the player the first of its quests by
     * somebody he knows (when the giver comes later); nobody when there is none.
     */
    private static String face(ServerPlayer player, QuestBook book, Trade trade, List<String> quests) {
        if (Givers.met(player, trade.giver()))
            return trade.giver();
        for (String id : quests) {
            Quest quest = book.quest(id);
            String giver = quest == null ? null : Givers.offeredBy(quest).orElse(null);
            if (giver != null && Givers.met(player, giver))
                return giver;
        }
        return "";
    }

    private static boolean opened(ServerPlayer player, StoryIndex story, String giver) {
        if (story.chapterCount() == 0 || !Givers.met(player, giver))
            return false;       // no chapters to say when: the trades show with their first quest
        int opens = story.opensAt(giver);
        return opens != Story.NO_CHAPTER && opens <= StoryProgress.reached(QuestProgress.get(player.server), player.getUUID());
    }

    /** The highest grade whose quest the player has done, or had before it moved to that quest, as the titles are given. */
    private static TradesView.Grade grade(ServerPlayer player, QuestBook book, Trade trade) {
        List<Trade.Grade> grades = trade.grades();
        for (int i = grades.size() - 1; i >= 0; i--) {
            Quest quest = book.quest(grades.get(i).quest());
            if (quest != null && (QuestStates.hasCompleted(player, quest)
                    || QuestStates.earnedAhead(player.server, player.getUUID(), quest.id())))
                return new TradesView.Grade(i + 1, grades.size(), trade.gradeKey(grades.get(i)), grades.get(i).name());
        }
        return new TradesView.Grade(0, grades.size(), "", "");
    }
}
