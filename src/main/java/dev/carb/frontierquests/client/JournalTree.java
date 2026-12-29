package dev.carb.frontierquests.client;

import dev.carb.frontierquests.api.client.ui.Rows;
import dev.carb.frontierquests.api.client.ui.ScrollList;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.view.QuestDyn;
import dev.carb.frontierquests.api.view.QuestInfo;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.api.view.StoryView;
import dev.carb.frontierquests.api.view.TradesView;
import dev.carb.frontierquests.api.view.HappeningsView;
import dev.carb.frontierquests.api.view.CollectionNotice;
import dev.carb.frontierquests.api.view.AlbumView;
import dev.carb.frontierquests.api.text.Texts;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The left column of the journal: one collapsible tree. Each quest giver with quests for the player is a row (face,
 * name, how many quests are active); opened, it lists its active quests and greyed previews. The givers stand in
 * parts (guide, road, work, dailies); a giver with quests in more than one part has a row in each. The work is first
 * the trades, each with its grade, its quests and how to go on, then by giver what belongs to no trade. A
 * separate "Done" row holds the completed quests of every giver; quests without a giver sit under "Other".
 * <p>
 * With a story file ({@link StoryView#present}) the tree opens on the <em>Story</em> part: the chapter reached, its missions with the quests under way for each and, for a mission with nothing under way,
 * who has the next step (the giver, never the quest: the story part holds no offers of an NPC), then the closed chapters, folded:
 * each opens on its missions and, under each, the quests of it the player completed, to read them again.
 * The missions under way stand only there; nothing of a later chapter is ever shown.
 * <p>
 * Right under the story, each only when it has something to show: the
 * <em>Events</em>, the event quests under way and the next day of each event of the town's calendar; the <em>Finds</em>, the
 * quests that began by themselves with something found or seen; and a line for each collection with a piece not yet looked at
 * or a full page to show ({@link CollectionNotice}), which opens its shelf in the other tab.
 * <p>
 * The collections are not in this tree: the same class builds the Collections tab ({@code albumMode}), a row per collection with its case of shelves ({@link CollectionShelves}).
 * <p>
 * The tree owns the grouping of the quests and builds the rows; the screen owns the selection and the layout. What is
 * expanded lives in {@link JournalMemory}. A text query (or the pinned-only filter) shows only the matching quests,
 * every giver open.
 */
final class JournalTree {
    private static final String OTHER = "";
    /** In a group key, before the id of a trade, where the others have a giver. */
    private static final String TRADE = "trade:";
    private static final int INDENT = 8;
    private static final ResourceLocation PIN_SPRITE = ResourceLocation.fromNamespaceAndPath("frontier_quests", "journal/pin_small");
    private static final ResourceLocation EVENTS_SIGN = ResourceLocation.fromNamespaceAndPath("frontier_quests", "journal/events");
    private static final ResourceLocation FINDS_SIGN = ResourceLocation.fromNamespaceAndPath("frontier_quests", "journal/finds");

    /** The parts of the journal, in the order they are shown; a group key is the part's code and the giver. */
    private enum Part {
        // the quests that explain the game come first, under Information; the dailies (repeatable quests)
        // have a part of their own
        // the collections are not here: they are the Album, a tab of their own
        GUIDE('0', "guide"), ROAD('1', "road"), EVENTS('4', "events"), FINDS('5', "finds"), WORK('2', "work"), DAILY('3', "daily");

        /** In front of the group keys the journal remembers: it never changes. */
        private final char code;
        private final String id;

        Part(char code, String id) {
            this.code = code;
            this.id = id;
        }

        /** The part of a quest: with a story file, a side quest with {@code main} is work ({@link QuestDyn#mission}). */
        static Part of(QuestView view) {
            QuestInfo info = view.info();
            return info.isGuide() ? GUIDE : view.dyn().mission() ? ROAD : info.repeatable() ? DAILY : WORK;
        }

        static Part ofKey(String key) {
            for (Part part : values())
                if (part.code == key.charAt(0))
                    return part;
            return WORK;
        }

        String key(String giver) {
            return code + giver;
        }

        Component title() {
            return Component.translatable("frontier_quests.gui.part." + id);
        }
    }

    private final Supplier<String> selected;
    private final Consumer<String> onSelect;
    /** Opens a quest wherever its page is, in the other tab too. */
    private final Consumer<String> onOpen;
    private final Map<String, List<QuestView>> groups = new LinkedHashMap<>();
    private final List<QuestView> completed = new ArrayList<>();
    private final Map<String, String> searchText = new HashMap<>();
    /** The story part: the missions under way, by id, shown in it and nowhere else in the tree. */
    private final Map<String, QuestView> storyQuests = new LinkedHashMap<>();
    private StoryView story = StoryView.NONE;
    /** The trades met, each with its next step: the quests of a trade stand under it and not under who gave them. */
    private TradesView trades = TradesView.NONE;
    /** The events of the town and what the player came upon, or NONE. */
    private HappeningsView happenings = HappeningsView.NONE;
    /** The Album tab instead of the quests: the pages opened, each with its pieces. */
    private final boolean albumMode;
    private AlbumView album = AlbumView.NONE;
    /** Every collection quest the journal has (pages, pieces found, missing pieces greyed), by id. */
    private final Map<String, QuestView> albumQuests = new LinkedHashMap<>();
    /** The shared quests of companions the player can join: a group of their own. */
    private final List<QuestView> joinable = new ArrayList<>();
    /** In the Album: how far down the row of each page is. */
    private final Map<String, Integer> shelfTops = new HashMap<>();
    private String query = "";
    private Font font;
    private ScrollList list;

    /**
     * @param selected the id of the selected quest, or null
     * @param onSelect called when a quest row is clicked
     * @param onOpen called when a row leads to a page of the other tab
     * @param albumMode the tree of the Album tab (the collections only), else of the quests (the collections never)
     */
    JournalTree(Supplier<String> selected, Consumer<String> onSelect, Consumer<String> onOpen, boolean albumMode) {
        this.selected = selected;
        this.onSelect = onSelect;
        this.onOpen = onOpen;
        this.albumMode = albumMode;
    }

    /** Binds the tree to the widgets of the current layout (the screen builds new ones on every resize). */
    void attach(Font font, ScrollList list) {
        this.font = font;
        this.list = list;
    }

    ScrollList list() {
        return list;
    }

    String query() {
        return query;
    }

    void setQuery(String text) {
        query = text.strip().toLowerCase(Locale.ROOT);
        refresh(true);
    }

    /** Rebuilds the rows from the current grouping. */
    void refresh(boolean resetScroll) {
        list.setRows(rows(), resetScroll);
    }

    // --- grouping ---

    /** In the archive ("Done"): every completed quest, a repeatable one too until it is taken again; guides once read. */
    static boolean isDone(QuestView view) {
        return view.dyn().status() == QuestStatus.COMPLETED && !view.info().teaser();
    }

    /**
     * The events hold the event quests under way only: once done they go back to their trade or their giver. The finds of a
     * trade go back to it too; the others are finds in the archive as well.
     */
    private Part partOf(QuestView view) {
        if (happenings.events().contains(view.id()) && !isDone(view))
            return Part.EVENTS;
        boolean find = happenings.finds().contains(view.id()) && !(isDone(view) && trades.withQuest(view.id()) != null);
        return find ? Part.FINDS : Part.of(view);
    }

    private String groupKey(QuestView view) {
        Part part = partOf(view);
        TradesView.Entry trade = part == Part.WORK ? trades.withQuest(view.id()) : null;
        return part.key(trade != null ? TRADE + trade.id() : view.info().giver().orElse(OTHER));
    }

    /** The trade a group of quests belongs to, or null when the group is a giver's. */
    @Nullable
    private TradesView.Entry tradeOf(String key) {
        String group = giverOf(key);
        if (group.startsWith(TRADE))
            for (TradesView.Entry trade : trades.trades())
                if (trade.id().equals(group.substring(TRADE.length())))
                    return trade;
        return null;
    }

    private static boolean isTrade(String key) {
        return giverOf(key).startsWith(TRADE);
    }

    /** The header over a group: the trades have their own, and what belongs to no trade is the other work. */
    private Component header(String key) {
        if (Part.ofKey(key) != Part.WORK || trades.trades().isEmpty())
            return Part.ofKey(key).title();
        return Component.translatable(isTrade(key) ? "frontier_quests.gui.part.trades" : "frontier_quests.gui.part.other_work");
    }

    private static String giverOf(String key) {
        return key.substring(1);
    }

    boolean wasJoinable(@Nullable String id) {
        return joinable.stream().anyMatch(quest -> quest.id().equals(id));
    }

    boolean wasCompleted(@Nullable String id) {
        return completed.stream().anyMatch(quest -> quest.id().equals(id));
    }

    /**
     * Regroups the given quests; the completed ones are sorted by title. {@code story}: the story part, or NONE; {@code album}:
     * the pages of the Album; {@code trades}: the trades met; {@code happenings}: the events and the finds.
     */
    void load(List<QuestView> all, StoryView story, AlbumView album, TradesView trades, HappeningsView happenings) {
        this.happenings = albumMode ? HappeningsView.NONE : happenings;
        this.trades = albumMode ? TradesView.NONE : trades;
        this.story = albumMode ? StoryView.NONE : story;
        this.album = album;
        groups.clear();
        completed.clear();
        searchText.clear();
        storyQuests.clear();
        albumQuests.clear();
        joinable.clear();
        for (QuestView view : all) {
            if (view.info().collection())
                albumQuests.put(view.id(), view);
            else if (albumMode)     // each tab its own: the Album holds the collections only
                continue;
            else if (isDone(view))
                completed.add(view);
            else if (view.dyn().joinable())
                joinable.add(view);
            else if (inStory(view))
                storyQuests.put(view.id(), view);
            else
                groups.computeIfAbsent(groupKey(view), k -> new ArrayList<>()).add(view);
        }
        groups.values().forEach(views -> views.sort(Comparator.comparing(this::isFreight)));    // the accounts last
        completed.sort((a, b) -> a.info().titleText(ClientJournal.CONTEXT).getString()
                .compareToIgnoreCase(b.info().titleText(ClientJournal.CONTEXT).getString()));
    }

    /** A mission of the story under way, or offered by a giver of the journal, with a story file: it stands in the story part. */
    private boolean inStory(QuestView view) {
        return story.present() && view.dyn().mission() && !view.info().teaser()
                && (view.dyn().status() == QuestStatus.ACTIVE || JournalPages.isOffer(view));
    }

    /** The row of the story part that stands for this quest: its own, or that of the open choice it is an answer of. */
    @Nullable
    private QuestView storyQuest(String id) {
        QuestView own = storyQuests.get(id);
        if (own != null || storyQuests.isEmpty())
            return own;
        QuestView answer = ClientJournal.quest(id);
        return answer == null ? null : answer.info().choice().map(choice -> storyQuests.get(choice.id())).orElse(null);
    }

    /** The rows of the story part that stand for these quests, each once. */
    private List<QuestView> storyQuests(List<String> ids) {
        return ids.stream().map(this::storyQuest).filter(java.util.Objects::nonNull).distinct().toList();
    }

    /** The quest to select when none is: the first mission under way, else the first one under way of the default group, else of the completed ones. */
    @Nullable
    String defaultQuest() {
        if (albumMode)
            return album.pages().isEmpty() ? albumQuests.keySet().stream().findFirst().orElse(null) : album.pages().get(0).id();
        if (!storyQuests.isEmpty())
            return storyQuests.values().stream().filter(view -> view.dyn().status() == QuestStatus.ACTIVE).findFirst()
                    .orElse(storyQuests.values().iterator().next()).id();
        String giver = defaultGiver();
        if (giver == null && !joinable.isEmpty())
            return joinable.get(0).id();
        return firstQuest(giver == null ? completed : groups.get(giver));
    }

    /** Opens the section holding this quest, including after it completes. */
    void reveal(QuestView view) {
        if (view.dyn().joinable())      // their group is always open
            return;
        if (albumMode) {
            AlbumView.Page page = album.pageWithPiece(view.id());
            if (page != null)
                JournalMemory.closedAlbumPages.remove(page.id());
            return;
        }
        if (isDone(view)) {
            JournalMemory.completedOpen = true;
            JournalMemory.openDoneGivers.add(groupKey(view));
        } else if (!inStory(view) && partOf(view) != Part.EVENTS && partOf(view) != Part.FINDS) {    // those parts are always open
            TradesView.Entry trade = tradeOf(groupKey(view));
            if (trade == null)
                JournalMemory.openGivers.add(groupKey(view));
            else {
                if (!tradeOpen(trade))
                    flipTrade(trade);
                if (isFreight(view))
                    JournalMemory.flippedMissions.add(freightKey(trade));
            }
        }
        for (StoryView.Part part : story.parts())      // and the mission holding it, if folded
            if ((part.quests().contains(view.id()) || storyQuests(part.quests()).contains(view)) && !missionOpen("story:", part, !part.done()))
                {
                String key = "story:" + part.title().key();
                if (!JournalMemory.flippedMissions.remove(key))
                    JournalMemory.flippedMissions.add(key);
            }
    }

    /** The first group (road, then work) with a quest under way, else the first group, else none. */
    @Nullable
    private String defaultGiver() {
        List<String> order = giverOrder();
        for (String key : order)
            if (active(key) > 0)
                return key;
        return order.isEmpty() ? null : order.get(0);
    }

    /** By part; in each, givers with active quests first, then by name, "Other" last. */
    private List<String> giverOrder() {
        List<String> ids = new ArrayList<>(groups.keySet());
        ids.sort((a, b) -> {
            int byPart = compareParts(a, b);
            if (byPart != 0)
                return byPart;
            boolean aa = active(a) > 0, ba = active(b) > 0;
            if (aa != ba)
                return aa ? -1 : 1;
            return giverLabel(a).getString().compareToIgnoreCase(giverLabel(b).getString());
        });
        return ids;
    }

    /** By part, the trades before the other work, then "Other" last; 0 when the two groups tie on both. */
    private static int compareParts(String a, String b) {
        if (Part.ofKey(a) != Part.ofKey(b))
            return Part.ofKey(a).compareTo(Part.ofKey(b));
        if (isTrade(a) != isTrade(b))
            return isTrade(a) ? -1 : 1;
        if (giverOf(a).equals(OTHER) != giverOf(b).equals(OTHER))
            return giverOf(a).equals(OTHER) ? 1 : -1;
        return 0;
    }

    /** The quests under way in a group, without the long accounts: those stay open for most of the game. */
    private int active(String giver) {
        int n = 0;
        for (QuestView view : groups.getOrDefault(giver, List.of()))
            if (view.dyn().status() == QuestStatus.ACTIVE && !isFreight(view))
                n++;
        return n;
    }

    private Component giverLabel(String key) {
        TradesView.Entry trade = tradeOf(key);
        if (trade != null)
            return tradeName(trade);
        String giver = giverOf(key);
        return giver.equals(OTHER) ? Component.translatable("frontier_quests.gui.other") : ClientJournal.giverName(giver);
    }

    @Nullable
    private static String firstQuest(List<QuestView> views) {
        if (views == null)
            return null;
        for (QuestView view : views)
            if (view.dyn().status() == QuestStatus.ACTIVE)
                return view.id();
        return views.isEmpty() ? null : views.get(0).id();
    }

    /** The giver's face from its skin; else its own icon; else the first icon one of its quests has; else nothing ("Other"). */
    @Nullable
    private Rows.Face face(String key) {
        TradesView.Entry trade = tradeOf(key);
        String giver = trade != null ? trade.giver() : giverOf(key);
        if (giver.equals(OTHER))
            return null;
        ResourceLocation skin = ClientJournal.giverSkin(giver);
        if (skin != null)
            return new Rows.Face(skin, ItemStack.EMPTY);
        if (!ClientJournal.giverIcon(giver).isEmpty())
            return new Rows.Face(null, ClientJournal.giverIcon(giver));
        for (QuestView view : groups.getOrDefault(key, List.of()))
            if (!view.info().icon().isEmpty())
                return new Rows.Face(null, view.info().icon());
        return null;
    }

    // --- rows ---

    /** The tree: a row per giver, and under an open giver its quests. A search shows only the matching quests, every giver open. */
    private List<ScrollList.Row> rows() {
        if (albumMode)
            return albumRows();
        boolean pinnedOnly = JournalMemory.pinnedOnly;
        boolean searching = !query.isEmpty() || pinnedOnly;
        List<ScrollList.Row> rows = new ArrayList<>();
        guideRows(rows, searching, pinnedOnly);
        joinRows(rows, searching, pinnedOnly);
        storyRows(rows, searching, pinnedOnly);
        eventRows(rows, searching, pinnedOnly);
        findRows(rows, searching, pinnedOnly);
        collectionRows(rows, pinnedOnly);
        tradeRows(rows, searching, pinnedOnly);
        Component part = null;
        for (String giver : giverOrder()) {
            if (Part.ofKey(giver) == Part.GUIDE || Part.ofKey(giver) == Part.EVENTS || Part.ofKey(giver) == Part.FINDS
                    || isTrade(giver))   // already above
                continue;
            List<QuestView> views = groups.get(giver);
            if (searching)
                views = views.stream().filter(view -> searchable(view).contains(query)
                        && (!pinnedOnly || view.dyn().pinned())).toList();
            if (views.isEmpty())
                continue;
            if (!header(giver).equals(part)) {
                part = header(giver);
                rows.add(Rows.header(part, Rows.GOLD, null, null));
            }
            boolean open = searching || JournalMemory.openGivers.contains(giver);
            rows.add(giverRow(giver, open, searching));
            if (open)
                questRows(rows, views);
        }
        if (!pinnedOnly)   // a completed quest is never pinned
            completedRows(rows, searching);
        if (rows.isEmpty())
            rows.addAll(Rows.wrap(font, Component.translatable(pinnedOnly && query.isEmpty() ? "frontier_quests.gui.pinned.none"
                            : searching ? "frontier_quests.gui.search.none" : "frontier_quests.gui.no_givers")
                    .withStyle(ChatFormatting.GRAY), list.width() - 6, 3, null));
        return rows;
    }

    /**
     * Information, on top of everything: the guide pages not yet read, in the order of the file, with no
     * giver row. A page read is completed and goes to the archive, so once all are read the part has no rows and no header.
     */
    private void guideRows(List<ScrollList.Row> rows, boolean searching, boolean pinnedOnly) {
        List<QuestView> pages = inPart(Part.GUIDE, searching, pinnedOnly);
        if (pages.isEmpty())
            return;
        rows.add(Rows.header(Part.GUIDE.title(), Rows.GOLD, null, null));
        pages.stream().sorted(Comparator.comparingInt(view -> view.info().guide()))
                .forEach(view -> rows.add(questRow(view, 1)));
    }

    /** The companions' quests to join, near the top; no header when there are none. One to join is never pinned. */
    private void joinRows(List<ScrollList.Row> rows, boolean searching, boolean pinnedOnly) {
        if (pinnedOnly)
            return;
        List<QuestView> views = searching
                ? joinable.stream().filter(view -> searchable(view).contains(query)).toList()
                : joinable;
        if (views.isEmpty())
            return;
        rows.add(Rows.header(Component.translatable("frontier_quests.gui.part.join"), Rows.GOLD, null, null));
        views.forEach(view -> rows.add(questRow(view, 1)));
    }

    /** The quests under way of a part that lists them without their givers, only the matching ones in a search. */
    private List<QuestView> inPart(Part part, boolean searching, boolean pinnedOnly) {
        List<QuestView> quests = new ArrayList<>();
        for (Map.Entry<String, List<QuestView>> group : groups.entrySet())
            if (Part.ofKey(group.getKey()) == part)
                quests.addAll(group.getValue());
        if (searching)
            quests.removeIf(view -> !searchable(view).contains(query) || pinnedOnly && !view.dyn().pinned());
        return quests;
    }

    private boolean matches(Component label) {
        return label.getString().toLowerCase(Locale.ROOT).contains(query);
    }

    // --- the events, the finds and the news of the collections ---

    /**
     * The events: the event quests under way (a mission stays in the story, and a click here opens it), then
     * the next day of each event of the calendar, gold on the day itself. These only say the name and the day: no page to open.
     */
    private void eventRows(List<ScrollList.Row> rows, boolean searching, boolean pinnedOnly) {
        List<ScrollList.Row> part = new ArrayList<>();
        if (!searching)
            for (String id : happenings.events())
                if (storyQuests.containsKey(id))
                    part.add(elsewhereRow("frontier_quests.gui.trade.in_story", storyQuests.get(id)));
        inPart(Part.EVENTS, searching, pinnedOnly).forEach(view -> part.add(questRow(view, 1)));
        long today = ClientJournal.today();
        if (!pinnedOnly)
            for (HappeningsView.Event event : happenings.calendar()) {
                Component label = event.label(today);
                if (!event.past(today) && matches(label))
                    part.addAll(Rows.wrap(font, label.copy().withColor((event.day() == today ? Rows.GOLD : Rows.TEXT) & 0xFFFFFF),
                            list.width() - 6, INDENT + 4, null));
            }
        addPart(rows, EVENTS_SIGN, Part.EVENTS, part);
    }

    private void findRows(List<ScrollList.Row> rows, boolean searching, boolean pinnedOnly) {
        addPart(rows, FINDS_SIGN, Part.FINDS,
                inPart(Part.FINDS, searching, pinnedOnly).stream().map(view -> questRow(view, 1)).toList());
    }

    private static void addPart(List<ScrollList.Row> rows, ResourceLocation sign, Part part, List<ScrollList.Row> content) {
        if (content.isEmpty())
            return;
        rows.add(Rows.header(sign, part.title(), Rows.GOLD));
        rows.addAll(content);
    }

    /** A line for each collection with something new: a full page to show to its keeper, or pieces not yet looked at. */
    private void collectionRows(List<ScrollList.Row> rows, boolean pinnedOnly) {
        if (pinnedOnly || !story.present())
            return;
        List<ScrollList.Row> part = new ArrayList<>();
        for (CollectionNotice notice : CollectionNotice.of(album, albumQuests::get, JournalMemory.seenPieces)) {
            ScrollList.Row row = noticeRow(notice);
            if (row != null)
                part.add(row);
        }
        if (part.isEmpty())
            return;
        rows.add(Rows.header(Component.translatable("frontier_quests.gui.part.collections"), Rows.GOLD, null, null));
        rows.addAll(part);
    }

    /** "Collection complete: show it to Alden", or "New piece: ...", with its item; a click opens its shelf. Null if a search leaves it out. */
    @Nullable
    private ScrollList.Row noticeRow(CollectionNotice notice) {
        AlbumView.Page page = notice.page();
        QuestView shown = albumQuests.get(!page.full() && notice.pieces().size() == 1 ? notice.pieces().get(0) : page.id());
        if (shown == null)
            return null;
        Component title = shown.info().titleText(ClientJournal.CONTEXT);
        Component label = !page.full()
                ? Component.translatable(notice.pieces().size() == 1 ? "frontier_quests.gui.album.new_piece" : "frontier_quests.gui.album.new_pieces", title)
                : ClientJournal.isNobody(page.giver()) ? Component.translatable("frontier_quests.gui.album.complete", title)
                : Component.translatable("frontier_quests.gui.album.complete_show", ClientJournal.giverName(page.giver()));
        if (!matches(label) && !matches(title))
            return null;
        Rows.Face face = shown.info().icon().isEmpty() ? null : new Rows.Face(null, shown.info().icon());
        return Rows.sentence(font, label, page.full() ? Rows.GOLD : Rows.TEXT, face, list.width(), INDENT, () -> {
            JournalMemory.closedAlbumPages.remove(page.id());
            onOpen.accept(page.full() ? page.id() : notice.pieces().get(0));
        });
    }

    /** The page of this piece (or this page) is on the screen: its pieces are no longer new. */
    void markSeen(String id) {
        AlbumView.Page page = pageOf(id);
        if (page != null)
            JournalMemory.seen(page);
    }

    /** How far down the list the page of this piece (or this page) begins. */
    int shelfTop(String id) {
        AlbumView.Page page = pageOf(id);
        return page == null ? 0 : shelfTops.getOrDefault(page.id(), 0);
    }

    @Nullable
    private AlbumView.Page pageOf(String id) {
        AlbumView.Page page = album.page(id);
        return page != null ? page : album.pageWithPiece(id);
    }

    private ScrollList.Row giverRow(String giver, boolean open, boolean searching) {
        int n = active(giver);
        // collections show no count, but a giver with collection quests under way is not greyed
        boolean busy = n > 0 || groups.getOrDefault(giver, List.of()).stream()
                .anyMatch(view -> view.dyn().status() == QuestStatus.ACTIVE || JournalPages.isOffer(view));
        Component label = Component.literal(open ? "▾ " : "▸ ").append(giverLabel(giver));
        return Rows.treeEntry(font, label, busy ? Rows.TEXT : Rows.MUTED, false, face(giver), n > 0 ? String.valueOf(n) : null, null,
                giverLabel(giver), list.width(), 0, () -> toggle(JournalMemory.openGivers, giver, searching));
    }

    /** Flips a group open or closed (not while searching, when everything is open) and rebuilds the rows. */
    private void toggle(java.util.Set<String> open, String key, boolean searching) {
        if (searching)
            return;
        if (!open.remove(key))
            open.add(key);
        refresh(false);
    }

    /**
     * A giver's current quests: active (main first), then what a giver of the journal offers, then greyed
     * previews (a missing piece of a collection with its label under it); for an op in creative, who is
     * sent every quest of the book, then also the ones locked, greyed, in book order.
     */
    private void questRows(List<ScrollList.Row> rows, List<QuestView> views) {
        List<QuestView> active = new ArrayList<>(), offers = new ArrayList<>(), preview = new ArrayList<>(), untaken = new ArrayList<>();
        for (QuestView view : views) {
            if (view.info().teaser())
                preview.add(view);
            else if (view.dyn().status() == QuestStatus.ACTIVE)
                active.add(view);
            else if (JournalPages.isOffer(view))
                offers.add(view);
            else
                untaken.add(view);
        }
        active.sort((a, b) -> Boolean.compare(b.dyn().mission(), a.dyn().mission()));
        for (List<QuestView> group : List.of(active, offers, preview, untaken))
            for (QuestView view : group) {
                rows.add(questRow(view, 1));
                if (view.info().teaser() && !view.info().subtitle().isEmpty())   // the album: where the piece is found
                    rows.addAll(Rows.wrap(font, Component.empty().append(view.info().subtitleText(ClientJournal.CONTEXT))
                            .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), list.width() - 6, 2 * INDENT + 4, null));
            }
    }

    /**
     * Completed quests are one section at the bottom of the tree, set apart by a gap. Inside it the quests are sorted
     * like the ones under way: by part and, in each part, by giver, each giver a row of its own that opens on its
     * completed quests.
     */
    private void completedRows(List<ScrollList.Row> rows, boolean searching) {
        int start = rows.size();
        completedSection(rows, searching);
        if (start == 0 || rows.size() == start)
            return;
        // the completed quests sit at the foot of the column when the tree is short, else 10 px below it
        int above = 0, below = 0;
        for (int i = 0; i < rows.size(); i++)
            if (i < start) above += rows.get(i).height();
            else below += rows.get(i).height();
        rows.add(start, Rows.spacer(Math.max(10, list.height() - above - below)));
    }

    private void completedSection(List<ScrollList.Row> rows, boolean searching) {
        List<QuestView> visible = searching
                ? completed.stream().filter(view -> searchable(view).contains(query)).toList()
                : completed;
        if (visible.isEmpty())
            return;
        boolean open = searching || JournalMemory.completedOpen;
        Component label = Component.literal(open ? "▾ " : "▸ ")
                .append(Component.translatable("frontier_quests.gui.done", visible.size()));
        rows.add(Rows.treeEntry(font, label, Rows.MUTED, false, null, null, null, null, list.width(), 0, () -> {
            if (searching)
                return;
            JournalMemory.completedOpen = !JournalMemory.completedOpen;
            refresh(false);
        }));
        if (!open)
            return;
        Map<String, List<QuestView>> byGiver = new LinkedHashMap<>();
        for (QuestView view : visible)
            byGiver.computeIfAbsent(groupKey(view), k -> new ArrayList<>()).add(view);
        List<String> order = new ArrayList<>(byGiver.keySet());
        order.sort((a, b) -> {
            int byPart = compareParts(a, b);
            return byPart != 0 ? byPart : giverLabel(a).getString().compareToIgnoreCase(giverLabel(b).getString());
        });
        Component part = null;
        for (String key : order) {
            if (!header(key).equals(part)) {
                part = header(key);
                rows.add(Rows.header(part, Rows.MUTED, null, null));
            }
            List<QuestView> quests = byGiver.get(key);
            boolean giverOpen = searching || JournalMemory.openDoneGivers.contains(key);
            Component name = Component.literal(giverOpen ? "▾ " : "▸ ").append(giverLabel(key));
            rows.add(Rows.treeEntry(font, name, Rows.MUTED, false, face(key), String.valueOf(quests.size()), null,
                    giverLabel(key), list.width(), INDENT, () -> toggle(JournalMemory.openDoneGivers, key, searching)));
            if (giverOpen)
                for (QuestView view : quests)
                    rows.add(questRow(view, 2));
        }
    }

    // --- the trades ---

    /**
     * The trades: first those with something to do, then those that wait ({@link #tradeRank}), each in the
     * order of the pack, with its grade, its quests under way and, when there are none, how to go on. A search
     * or the pinned-only filter shows only the trades with a matching quest, without the rest.
     */
    private void tradeRows(List<ScrollList.Row> rows, boolean searching, boolean pinnedOnly) {
        boolean first = true;
        for (TradesView.Entry trade : trades.trades().stream().sorted(Comparator.comparingInt(this::tradeRank)).toList()) {
            List<QuestView> views = groups.getOrDefault(Part.WORK.key(TRADE + trade.id()), List.of());
            if (searching)
                views = views.stream().filter(view -> searchable(view).contains(query)
                        && (!pinnedOnly || view.dyn().pinned())).toList();
            if (searching && views.isEmpty())
                continue;
            if (first)
                rows.add(Rows.header(Component.translatable("frontier_quests.gui.part.trades"), Rows.GOLD, null, null));
            first = false;
            boolean open = searching || tradeOpen(trade);
            rows.add(tradeRow(trade, open, searching));
            if (!open)
                continue;
            boolean talk = trade.step().kind() == TradesView.Kind.TALK;
            if (!searching && talk)     // who to talk to is the thing to do next: on top
                stepRow(rows, trade);
            questRows(rows, views.stream().filter(view -> !isFreight(view)).toList());
            if (!searching) {
                elsewhereRows(rows, trade);
                if (!talk)
                    stepRow(rows, trade);
            }
            freightRows(rows, trade, views.stream().filter(this::isFreight).toList(), searching);
        }
    }

    /** The freight, at the foot of a trade: its long accounts, folded unless opened by hand. */
    private void freightRows(List<ScrollList.Row> rows, TradesView.Entry trade, List<QuestView> accounts, boolean searching) {
        if (accounts.isEmpty())
            return;
        boolean open = searching || JournalMemory.flippedMissions.contains(freightKey(trade));
        Component name = Component.translatable("frontier_quests.gui.trade.freight");
        rows.add(Rows.treeEntry(font, Component.literal(open ? "▾ " : "▸ ").append(name), Rows.MUTED, false, null,
                String.valueOf(accounts.size()), null, name, list.width(), INDENT,
                () -> toggle(JournalMemory.flippedMissions, freightKey(trade), searching)));
        if (open)
            accounts.forEach(view -> rows.add(questRow(view, 2)));
    }

    private static String freightKey(TradesView.Entry trade) {
        return "trade_freight:" + trade.id();
    }

    /** A long account standing in its trade; until the trade shows, it is like any other work. */
    private boolean isFreight(QuestView view) {
        TradesView.Entry trade = trades.withQuest(view.id());
        return trade != null && trade.freight().contains(view.id());
    }

    private static final int WAITING = 2;

    /** Where a trade stands: 0 with quests under way, 1 with a step to take now, 2 while it waits, 3 when it is done. */
    private int tradeRank(TradesView.Entry trade) {
        if (underWay(trade) > 0)
            return 0;
        return switch (trade.step().kind()) {
            case TALK, FINISH -> 1;
            case WAIT, NOTHING, NONE -> WAITING;
            case DONE -> 3;
        };
    }

    /** How many quests of the trade are under way, its long accounts apart, in whatever part of the journal they stand. */
    private int underWay(TradesView.Entry trade) {
        return active(Part.WORK.key(TRADE + trade.id())) + (int) inStory(trade).stream().filter(view -> view.dyn().status() == QuestStatus.ACTIVE).count() + inPart(Part.EVENTS, trade).size()
                + inPart(Part.FINDS, trade).size();
    }

    private static Component tradeName(TradesView.Entry trade) {
        return Component.literal(Texts.translate(trade.key(), trade.english()));
    }

    /** "Blacksmith · Striker (1/4)", and how many quests of it are under way; the tooltip says which grade it is. A trade done is ticked. */
    private ScrollList.Row tradeRow(TradesView.Entry trade, boolean open, boolean searching) {
        String key = Part.WORK.key(TRADE + trade.id());
        boolean done = trade.step().kind() == TradesView.Kind.DONE;
        TradesView.Grade grade = trade.grade();
        MutableComponent name = tradeName(trade).copy(), full = name;
        if (grade.number() > 0) {
            name = name.append(" · " + Texts.translate(grade.key(), grade.english()));
            full = Component.translatable("frontier_quests.gui.trade.grade", name.copy(), grade.number(), grade.of());
            name = name.append(" (" + grade.number() + "/" + grade.of() + ")");
        }
        Component label = Component.literal((open ? "▾ " : "▸ ") + (done ? "✔ " : "")).append(name);
        int n = underWay(trade);
        boolean busy = tradeRank(trade) < WAITING;
        return Rows.treeEntry(font, label, busy ? Rows.TEXT : Rows.MUTED, false, face(key), n > 0 ? String.valueOf(n) : null, null,
                full, list.width(), 0, () -> {
                    if (searching)
                        return;
                    flipTrade(trade);
                    refresh(false);
                });
    }

    /** A trade shows its rows unless folded by hand; one done is folded unless opened by hand. */
    private static boolean tradeOpen(TradesView.Entry trade) {
        return (trade.step().kind() != TradesView.Kind.DONE) != JournalMemory.flippedMissions.contains(foldKey(trade));
    }

    private static void flipTrade(TradesView.Entry trade) {
        if (!JournalMemory.flippedMissions.remove(foldKey(trade)))
            JournalMemory.flippedMissions.add(foldKey(trade));
    }

    private static String foldKey(TradesView.Entry trade) {
        return (trade.step().kind() == TradesView.Kind.DONE ? "trade_done:" : "trade:") + trade.id();
    }

    /** The missions of the story part that belong to the trade. */
    private List<QuestView> inStory(TradesView.Entry trade) {
        return storyQuests(trade.quests());
    }

    /** The quests under way of the trade that stand in this part: the events, the finds. */
    private List<QuestView> inPart(Part part, TradesView.Entry trade) {
        return inPart(part, false, false).stream().filter(view -> trade.quests().contains(view.id())).toList();
    }

    /** Where its missions, its event quests and its finds are: they stand in the parts above, and a click here opens their page. */
    private void elsewhereRows(List<ScrollList.Row> rows, TradesView.Entry trade) {
        inStory(trade).forEach(view -> rows.add(elsewhereRow("frontier_quests.gui.trade.in_story", view)));
        inPart(Part.EVENTS, trade).forEach(view -> rows.add(elsewhereRow("frontier_quests.gui.trade.in_events", view)));
        inPart(Part.FINDS, trade).forEach(view -> rows.add(elsewhereRow("frontier_quests.gui.trade.in_finds", view)));
    }

    /** "In the Story: ...": a quest that stands in another part; a click opens its page. */
    private ScrollList.Row elsewhereRow(String key, QuestView view) {
        Component label = Component.translatable(key, view.info().titleText(ClientJournal.CONTEXT));
        return Rows.treeEntry(font, label, view.dyn().mission() ? Rows.GOLD : Rows.TEXT, false, null, null, null, label, list.width(), INDENT,
                () -> onSelect.accept(view.id()));
    }

    /** How to go on: who to talk to, the quest to finish first (a click opens it), the chapter to wait for, or nothing for now. */
    private void stepRow(List<ScrollList.Row> rows, TradesView.Entry trade) {
        TradesView.Step step = trade.step();
        switch (step.kind()) {
            case TALK -> step.givers().stream().filter(giver -> !offerListed(trade, giver))
                    .forEach(giver -> rows.add(nextStepRow(giver, 1)));
            case FINISH -> {
                QuestView first = ClientJournal.quest(step.quest());
                if (first == null)
                    return;
                Component label = Component.translatable("frontier_quests.gui.trade.finish", first.info().titleText(ClientJournal.CONTEXT));
                rows.add(Rows.treeEntry(font, label, Rows.TEXT, false, null, null, null, label, list.width(), INDENT,
                        () -> {
                            if (!first.info().collection())     // its page is in the Collections tab
                                onSelect.accept(step.quest());
                        }));
            }
            case WAIT -> rows.add(quietRow(Component.translatable("frontier_quests.gui.trade.wait", step.chapter())));
            case NOTHING -> rows.add(quietRow(Component.translatable("frontier_quests.gui.trade.nothing")));
            case NONE, DONE -> { }
        }
    }

    /** Whether the trade already lists an offer of this giver of the journal: the row that says one is waiting adds nothing. */
    private boolean offerListed(TradesView.Entry trade, String giver) {
        return java.util.stream.Stream.concat(groups.getOrDefault(Part.WORK.key(TRADE + trade.id()), List.of()).stream(), inStory(trade).stream())
                .anyMatch(view -> isOfferOf(view, giver));
    }

    private static boolean isOfferOf(QuestView view, String giver) {
        return JournalPages.isOffer(view) && view.info().giver().filter(giver::equals).isPresent();
    }

    private ScrollList.Row quietRow(Component label) {
        return Rows.treeEntry(font, label, Rows.MUTED, false, null, null, null, label, list.width(), INDENT, () -> {});
    }

    // --- the Album ---

    /**
     * The Collections tab: a row per collection opened, in
     * book order, with how many places are filled; open, its case of shelves ({@link CollectionShelves}), a cell per piece
     * in the order of the collection: the pieces on the shelf stand in their cells, the missing ones leave them empty. A
     * full collection waiting to be shown is gold, one shown is ticked. A search keeps the collections that match and
     * marks the matching cells. Collection quests on no page (none in the pack) come last.
     */
    private List<ScrollList.Row> albumRows() {
        boolean searching = !query.isEmpty();
        List<ScrollList.Row> rows = new ArrayList<>();
        java.util.Set<String> placed = new java.util.HashSet<>();
        shelfTops.clear();
        for (AlbumView.Page page : album.pages()) {
            placed.add(page.id());
            placed.addAll(page.pieces());
            QuestView collector = albumQuests.get(page.id());
            if (collector == null)
                continue;
            List<QuestView> pieces = new ArrayList<>();
            List<CollectionShelves.Cell> cells = new ArrayList<>();
            boolean anyMatch = searching && searchable(collector).contains(query);
            for (String id : page.pieces()) {
                QuestView piece = albumQuests.get(id);
                if (piece != null)
                    pieces.add(piece);
                boolean match = searching && piece != null && searchable(piece).contains(query);
                anyMatch |= match;
                cells.add(cell(id, piece, match, page.icon(id)));
            }
            if (searching && !anyMatch)
                continue;
            boolean open = searching || !JournalMemory.closedAlbumPages.contains(page.id());
            shelfTops.put(page.id(), rows.stream().mapToInt(ScrollList.Row::height).sum());
            rows.add(pageRow(page, collector, pieces, open));
            if (open) {
                rows.addAll(CollectionShelves.shelf(cells, list.width(), selected, onSelect));
                rows.add(Rows.spacer(4));
            }
        }
        List<QuestView> loose = albumQuests.values().stream().filter(view -> !placed.contains(view.id())
                && (!searching || searchable(view).contains(query))).toList();
        if (!loose.isEmpty()) {
            rows.add(Rows.header(Component.translatable("frontier_quests.gui.album.loose"), Rows.GOLD, null, null));
            loose.forEach(view -> rows.add(questRow(view, 1)));
        }
        if (rows.isEmpty())
            rows.addAll(Rows.wrap(font, Component.translatable(searching ? "frontier_quests.gui.search.none" : "frontier_quests.gui.album.empty")
                    .withStyle(ChatFormatting.GRAY), list.width() - 6, 3, null));
        return rows;
    }

    /**
     * The cell of a piece: on the shelf once its quest is completed, in the shade while found and not yet shown, its
     * item greyed when missing. The tooltip says the title the journal already shows for it.
     */
    private static CollectionShelves.Cell cell(String id, @Nullable QuestView piece, boolean match, String icon) {
        if (piece == null)      // not in the journal at all: its item greyed in a place that cannot be opened
            return new CollectionShelves.Cell(id, greyIcon(icon), CollectionShelves.State.EMPTY, null, false);
        QuestStatus status = piece.dyn().status();
        CollectionShelves.State state = piece.info().teaser() ? CollectionShelves.State.EMPTY
                : status == QuestStatus.COMPLETED ? CollectionShelves.State.SHELVED
                : status == QuestStatus.ACTIVE ? CollectionShelves.State.FOUND : CollectionShelves.State.EMPTY;
        ItemStack shown = state == CollectionShelves.State.EMPTY && piece.info().icon().isEmpty() ? greyIcon(icon) : piece.info().icon();
        return new CollectionShelves.Cell(id, shown, state, piece.info().titleText(ClientJournal.CONTEXT), match);
    }

    /** The item of a missing piece, from the id the album sends; empty when unknown. */
    private static ItemStack greyIcon(String icon) {
        ResourceLocation key = icon.isEmpty() ? null : ResourceLocation.tryParse(icon);
        return key == null ? ItemStack.EMPTY
                : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(key).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    /**
     * A page of the Album: its title, the places filled out of all, gold when full and waiting to be shown, ticked once
     * shown. A click selects the page; a click on the page already selected folds it or opens it.
     */
    private ScrollList.Row pageRow(AlbumView.Page page, QuestView collector, List<QuestView> pieces, boolean open) {
        Component title = collector.info().titleText(ClientJournal.CONTEXT);
        long filled = pieces.stream().filter(view -> view.dyn().status() == QuestStatus.COMPLETED).count();
        Component label = Component.literal(open ? "▾ " : "▸ ").append(page.shown() ? Component.literal("✔ ").append(title) : title);
        int color = page.shown() ? 0xFF8FB08F : page.full() ? Rows.GOLD : Rows.TEXT;
        Rows.Face face = collector.info().icon().isEmpty() ? null : new Rows.Face(null, collector.info().icon());
        return Rows.treeEntry(font, label, color, page.id().equals(selected.get()), face, filled + "/" + pieces.size(), null,
                title, list.width(), 0, () -> {
                    if (page.id().equals(selected.get()) && query.isEmpty()) {
                        if (!JournalMemory.closedAlbumPages.remove(page.id()))
                            JournalMemory.closedAlbumPages.add(page.id());
                    }
                    onSelect.accept(page.id());
                });
    }

    // --- the story part ---

    /**
     * The story part, on top: the chapter reached, each mission with its quests under way and who has its next step, the
     * missions of the story that belong to no mission shown, then the closed chapters (folded). A search or the
     * pinned-only filter shows only the matching missions under way, without the rest.
     */
    private void storyRows(List<ScrollList.Row> rows, boolean searching, boolean pinnedOnly) {
        if (!story.present())
            return;
        Component header = Component.translatable("frontier_quests.gui.part.story");
        if (searching) {
            List<QuestView> matching = storyQuests.values().stream()
                    .filter(view -> searchable(view).contains(query) && (!pinnedOnly || view.dyn().pinned())).toList();
            if (matching.isEmpty())
                return;
            rows.add(Rows.header(header, Rows.GOLD, null, null));
            matching.forEach(view -> rows.add(questRow(view, 1)));
            return;
        }
        rows.add(Rows.header(header, Rows.GOLD, null, null));
        if (!story.beyondWritten())
            rows.addAll(Rows.wrap(font, chapterLabel(story.chapter()).copy().withColor(Rows.GOLD & 0xFFFFFF), list.width() - 6, 3, null));
        java.util.Set<String> shown = new java.util.HashSet<>();
        Map<String, QuestView> done = new HashMap<>();
        for (QuestView view : completed)
            done.put(view.id(), view);
        for (StoryView.Part part : story.parts()) {
            boolean titled = !part.title().key().isEmpty();
            int depth = titled ? 2 : 1;
            boolean open = !titled || missionOpen("story:", part, !part.done());
            if (titled)
                rows.add(missionRow("story:", part, open, INDENT));
            if (!open) {   // folded: its quests stay inside it, not listed loose below
                shown.addAll(part.quests());
                storyQuests(part.quests()).forEach(view -> shown.add(view.id()));
                continue;
            }
            // what to do now comes first: who to talk to, the quests under way, then those done to read again
            for (String giver : part.givers())
                rows.add(nextStepRow(giver, depth));
            for (QuestView view : storyQuests(part.quests()))
                if (shown.add(view.id()))
                    rows.add(questRow(view, depth));
            for (String id : part.quests())
                if (done.containsKey(id) && shown.add(id))
                    rows.add(questRow(done.get(id), depth));
        }
        for (QuestView view : storyQuests.values())     // a mission under way no part named (past the last chapter written)
            if (shown.add(view.id()))
                rows.add(questRow(view, 1));
        pastRows(rows);
    }

    /** "Chapter 4 · New Neighbors", "Prologue · The End of the Line": in the language of the stories. */
    private static Component chapterLabel(StoryView.Title chapter) {
        String title = Texts.translate(chapter.key(), chapter.english());
        return chapter.number() == 0 ? Component.translatable("frontier_quests.gui.story.prologue", title)
                : Component.translatable("frontier_quests.gui.story.chapter", chapter.number(), title);
    }

    /**
     * Whether a mission shows its quests: by default the missions under way are open and the ones done folded (in the
     * closed chapters all open, the chapter being folded already); a click flips it and the journal remembers.
     */
    private static boolean missionOpen(String where, StoryView.Part part, boolean byDefault) {
        return byDefault != JournalMemory.flippedMissions.contains(where + part.title().key());
    }

    /** A mission's title, folding its quests; a mission done is ticked and greyed. Not a quest: its quests are the rows under it. */
    private ScrollList.Row missionRow(String where, StoryView.Part part, boolean open, int indent) {
        Component title = Component.literal(Texts.translate(part.title().key(), part.title().english()));
        Component label = Component.literal(open ? "▾ " : "▸ ").append(part.done() ? Component.literal("✔ ").append(title) : title);
        // how many of its quests are still to do, as the givers' rows show it, folded or not
        long toDo = storyQuests(part.quests()).size();
        return Rows.treeEntry(font, label, part.done() ? Rows.MUTED : Rows.TEXT, false, null, toDo > 0 ? String.valueOf(toDo) : null, null, title,
                list.width(), indent, () -> toggle(JournalMemory.flippedMissions, where + part.title().key(), false));
    }

    /** The next step waits in the journal itself: a click opens the offer. */
    private ScrollList.Row nextOfferRow(String giver, int depth) {
        Component label = Component.translatable("frontier_quests.gui.story.next_offer");
        return Rows.treeEntry(font, label, Rows.GOLD, false, null, null, null, label, list.width(), depth * INDENT,
                () -> java.util.stream.Stream.concat(storyQuests.values().stream(), groups.values().stream().flatMap(List::stream))
                        .filter(view -> isOfferOf(view, giver)).findFirst().ifPresent(view -> onOpen.accept(view.id())));
    }

    /**
     * Who has the next step of a mission with nothing under way: the giver's face and name, never the quest. In gold, the
     * thing to do next in the story.
     */
    private ScrollList.Row nextStepRow(String giver, int depth) {
        if (ClientJournal.journalGivers().has(giver))
            return nextOfferRow(giver, depth);
        Component name = ClientJournal.giverName(giver);
        Component label = Component.translatable("frontier_quests.gui.story.next_step", name);
        ResourceLocation skin = ClientJournal.giverSkin(giver);
        return Rows.treeEntry(font, label, Rows.GOLD, false, skin == null ? null : new Rows.Face(skin, ItemStack.EMPTY),
                null, null, label, list.width(), depth * INDENT, () -> {});
    }

    /**
     * The closed chapters, folded under one row; each chapter folded too, opening on its missions and, under each, the
     * quests of it the player completed (the same pages as in "Done"), to read them again.
     */
    private void pastRows(List<ScrollList.Row> rows) {
        if (story.past().isEmpty())
            return;
        boolean open = JournalMemory.storyPastOpen;
        Component label = Component.literal(open ? "▾ " : "▸ ")
                .append(Component.translatable("frontier_quests.gui.story.past", story.past().size()));
        rows.add(Rows.treeEntry(font, label, Rows.MUTED, false, null, null, null, null, list.width(), 0, () -> {
            JournalMemory.storyPastOpen = !JournalMemory.storyPastOpen;
            refresh(false);
        }));
        if (!open)
            return;
        Map<String, QuestView> done = new HashMap<>();
        for (QuestView view : completed)
            done.put(view.id(), view);
        for (StoryView.Past chapter : story.past()) {
            String key = chapter.title().key();
            boolean chapterOpen = JournalMemory.openPastChapters.contains(key);
            Component title = chapterLabel(chapter.title());
            Component row = Component.literal(chapterOpen ? "▾ " : "▸ ").append(Component.literal("✔ ")).append(title);
            rows.add(Rows.treeEntry(font, row, Rows.MUTED, false, null, null, null, title, list.width(), INDENT,
                    () -> toggle(JournalMemory.openPastChapters, key, false)));
            if (!chapterOpen)
                continue;
            for (StoryView.Part mission : chapter.missions()) {
                boolean missionOpen = missionOpen("past:", mission, true);
                rows.add(missionRow("past:", mission, missionOpen, 2 * INDENT));
                if (!missionOpen)
                    continue;
                for (String id : mission.quests()) {
                    QuestView view = done.get(id);
                    if (view != null)
                        rows.add(questRow(view, 3));
                }
            }
        }
    }

    /** Everything a player can read of a quest, in lower case; built once per quest until the journal changes. */
    private String searchable(QuestView view) {
        return searchText.computeIfAbsent(view.id(), id -> {
            QuestInfo info = view.info();
            StringBuilder text = new StringBuilder(info.titleText(ClientJournal.CONTEXT).getString());
            if (!info.teaser()) {
                text.append('\n').append(info.subtitleText(ClientJournal.CONTEXT).getString())
                        .append('\n').append(info.descriptionText(ClientJournal.CONTEXT).getString());
                for (int i = 0, shown = info.shownTasks(view.dyn()); i < shown; i++)   // not the tasks still kept for their turn
                    text.append('\n').append(info.taskLabel(i, ClientJournal.CONTEXT).getString());
            }
            return text.toString().toLowerCase(Locale.ROOT);
        });
    }

    private ScrollList.Row questRow(QuestView view, int depth) {
        QuestInfo info = view.info();
        QuestDyn dyn = view.dyn();
        Component title = info.titleText(ClientJournal.CONTEXT);
        int color;
        Component label;
        if (info.teaser() || dyn.status() != QuestStatus.ACTIVE && dyn.status() != QuestStatus.COMPLETED && !JournalPages.isOffer(view)) {
            color = Rows.MUTED;
            label = title;
        } else if (JournalPages.isOffer(view)) {     // to be read and accepted or joined here
            color = 0xFFFFE08A;
            label = Component.literal("! ").append(title);
        } else if (dyn.status() == QuestStatus.COMPLETED) {
            color = 0xFF8FB08F;
            label = Component.literal("✔ ").append(title);
        } else {
            color = dyn.mission() ? Rows.GOLD : Rows.TEXT;
            label = dyn.mission() ? Component.literal("★ ").append(title) : title;
        }
        ResourceLocation badge = dyn.pinned() ? PIN_SPRITE : null;
        return Rows.treeEntry(font, label, color, view.id().equals(selected.get()), null, null, badge, title, list.width(),
                depth * INDENT, () -> onSelect.accept(view.id()));
    }
}
