package dev.carb.frontierquests.api.client;

import dev.carb.frontierquests.api.client.ui.QuestPane;
import dev.carb.frontierquests.api.text.Markup;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.client.ClientJournal;
import dev.carb.frontierquests.client.JournalScreen;
import dev.carb.frontierquests.client.QuestPagePane;
import java.util.function.Consumer;
import org.jetbrains.annotations.Nullable;

/**
 * Client facade of the quest journal: the quests the server last sent, the text contexts, the journal screen and the
 * quest page widget. Client only: never touch this class from common or server code.
 */
public final class QuestJournalClient {
    /** Text context of narrative text: item names in the client's language, no other tags. */
    public static final Markup.Context CONTEXT = ClientJournal.CONTEXT;
    /** Like {@link #CONTEXT}, and {@code <item>} tags get a small icon before the name. */
    public static final Markup.Context PAGE_CONTEXT = ClientJournal.PAGE_CONTEXT;

    private QuestJournalClient() {}

    /** The quest with this id as the client knows it, or null. */
    public static @Nullable QuestView quest(String id) {
        return ClientJournal.quest(id);
    }

    /** Every quest the client knows, with its status for this player. */
    public static java.util.List<QuestView> quests() {
        return ClientJournal.quests();
    }

    /** Counter that changes whenever the quest list from the server changes; compare it to rebuild caches. */
    public static int version() {
        return ClientJournal.version();
    }

    /** Opens the journal, on this quest if given and present. */
    public static void open(@Nullable String questId) {
        JournalScreen.open(questId);
    }

    /** A quest page widget in the given rectangle; {@code onQuest} receives the id of a clicked quest link. */
    public static QuestPane pagePane(int x, int y, int w, int h, @Nullable Consumer<String> onQuest) {
        return new QuestPagePane(x, y, w, h, onQuest);
    }
}
