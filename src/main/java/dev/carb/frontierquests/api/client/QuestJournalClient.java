package dev.carb.frontierquests.api.client;

import dev.carb.frontierquests.api.client.ui.QuestPane;
import dev.carb.frontierquests.api.text.Markup;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.client.ClientJournal;
import dev.carb.frontierquests.client.JournalScreen;
import dev.carb.frontierquests.client.QuestPagePane;
import java.util.function.Consumer;
import org.jetbrains.annotations.Nullable;

public final class QuestJournalClient {
    public static final Markup.Context CONTEXT = ClientJournal.CONTEXT;
    public static final Markup.Context PAGE_CONTEXT = ClientJournal.PAGE_CONTEXT;

    private QuestJournalClient() {}

    public static @Nullable QuestView quest(String id) {
        return ClientJournal.quest(id);
    }

    public static java.util.List<QuestView> quests() {
        return ClientJournal.quests();
    }

    public static int version() {
        return ClientJournal.version();
    }

    public static void open(@Nullable String questId) {
        JournalScreen.open(questId);
    }

    public static QuestPane pagePane(int x, int y, int w, int h, @Nullable Consumer<String> onQuest) {
        return new QuestPagePane(x, y, w, h, onQuest);
    }
}
