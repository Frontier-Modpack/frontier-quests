package dev.carb.frontierquests.trade;

import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.quest.QuestBook;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

public final class TradeIndex {
    private final List<Trade> trades;
    private final Map<String, Trade> tradeOf = new HashMap<>();
    private final Map<Trade, List<Quest>> questsOf = new HashMap<>();
    private final List<ValidationIssue> issues = new ArrayList<>();

    private TradeIndex(List<Trade> trades) {
        this.trades = trades;
    }

    public static TradeIndex build(List<Trade> trades, QuestBook book) {
        TradeIndex index = new TradeIndex(trades);
        index.fill(book);
        return index;
    }

    private void fill(QuestBook book) {
        for (Trade trade : trades) {
            for (String id : trade.quests())
                if (!Trade.isPrefix(id))
                    putWhole(id, trade, book);
            for (String id : trade.freight())
                putWhole(id, trade, book);
        }
        Set<String> whole = new HashSet<>(tradeOf.keySet());
        for (Trade trade : trades)
            for (String prefix : trade.quests()) {
                if (!Trade.isPrefix(prefix))
                    continue;
                boolean any = false;
                for (Quest quest : book.quests()) {
                    any |= quest.id().startsWith(prefix.substring(0, prefix.length() - 1));
                    if (!whole.contains(quest.id()) && trade.takes(prefix, quest))
                        put(quest.id(), trade);
                }
                if (!any)
                    issues.add(ValidationIssue.error(where(trade), "no quest answers to '" + prefix + "'"));
            }
        for (Trade trade : trades)
            for (Trade.Grade grade : trade.grades())
                if (tradeOf.get(grade.quest()) != trade)
                    issues.add(ValidationIssue.error(where(trade), "grade '" + grade.id() + "' is earned with '" + grade.quest()
                            + "', which is not a quest of the trade"));
        for (Quest quest : book.quests()) {
            Trade trade = tradeOf.get(quest.id());
            if (trade != null)
                questsOf.computeIfAbsent(trade, t -> new ArrayList<>()).add(quest);
        }
        questsOf.replaceAll((trade, quests) -> List.copyOf(quests));
    }

    private void putWhole(String id, Trade trade, QuestBook book) {
        if (book.quest(id) == null)
            issues.add(ValidationIssue.error(where(trade), "names unknown quest '" + id + "'"));
        else
            put(id, trade);
    }

    private void put(String id, Trade trade) {
        Trade had = tradeOf.putIfAbsent(id, trade);
        if (had != null && had != trade)
            issues.add(ValidationIssue.error(where(trade), "quest '" + id + "' already belongs to the trade " + had.id()));
    }

    private static String where(Trade trade) {
        return "trade " + trade.id();
    }

    public List<Trade> trades() {
        return trades;
    }

    @Nullable
    public Trade tradeOf(String questId) {
        return tradeOf.get(questId);
    }

    public List<Quest> questsOf(Trade trade) {
        return questsOf.getOrDefault(trade, List.of());
    }

    public List<Quest> stepsOf(Trade trade) {
        return questsOf(trade).stream().filter(quest -> !trade.freight().contains(quest.id())).toList();
    }

    public List<ValidationIssue> issues() {
        return List.copyOf(issues);
    }
}
