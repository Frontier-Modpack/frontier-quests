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

final class JournalTree {
    private static final String OTHER = "";
    private static final String TRADE = "trade:";
    private static final int INDENT = 8;
    private static final ResourceLocation PIN_SPRITE = ResourceLocation.fromNamespaceAndPath("frontier_quests", "journal/pin_small");
    private static final ResourceLocation EVENTS_SIGN = ResourceLocation.fromNamespaceAndPath("frontier_quests", "journal/events");
    private static final ResourceLocation FINDS_SIGN = ResourceLocation.fromNamespaceAndPath("frontier_quests", "journal/finds");

    private enum Part {
        GUIDE('0', "guide"), ROAD('1', "road"), EVENTS('4', "events"), FINDS('5', "finds"), WORK('2', "work"), DAILY('3', "daily");

        private final char code;
        private final String id;

        Part(char code, String id) {
            this.code = code;
            this.id = id;
        }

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
    private final Consumer<String> onOpen;
    private final Map<String, List<QuestView>> groups = new LinkedHashMap<>();
    private final List<QuestView> completed = new ArrayList<>();
    private final Map<String, String> searchText = new HashMap<>();
    private final Map<String, QuestView> storyQuests = new LinkedHashMap<>();
    private StoryView story = StoryView.NONE;
    private TradesView trades = TradesView.NONE;
    private HappeningsView happenings = HappeningsView.NONE;
    private final boolean albumMode;
    private AlbumView album = AlbumView.NONE;
    private final Map<String, QuestView> albumQuests = new LinkedHashMap<>();
    private final Map<String, Integer> shelfTops = new HashMap<>();
    private String query = "";
    private Font font;
    private ScrollList list;

    JournalTree(Supplier<String> selected, Consumer<String> onSelect, Consumer<String> onOpen, boolean albumMode) {
        this.selected = selected;
        this.onSelect = onSelect;
        this.onOpen = onOpen;
        this.albumMode = albumMode;
    }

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

    void refresh(boolean resetScroll) {
        list.setRows(rows(), resetScroll);
    }

    static boolean isDone(QuestView view) {
        return view.dyn().status() == QuestStatus.COMPLETED && !view.info().teaser();
    }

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

    private Component header(String key) {
        if (Part.ofKey(key) != Part.WORK || trades.trades().isEmpty())
            return Part.ofKey(key).title();
        return Component.translatable(isTrade(key) ? "frontier_quests.gui.part.trades" : "frontier_quests.gui.part.other_work");
    }

    private static String giverOf(String key) {
        return key.substring(1);
    }

    boolean wasCompleted(@Nullable String id) {
        return completed.stream().anyMatch(quest -> quest.id().equals(id));
    }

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
        for (QuestView view : all) {
            if (view.info().collection())
                albumQuests.put(view.id(), view);
            else if (albumMode)
                continue;
            else if (isDone(view))
                completed.add(view);
            else if (inStory(view))
                storyQuests.put(view.id(), view);
            else
                groups.computeIfAbsent(groupKey(view), k -> new ArrayList<>()).add(view);
        }
        groups.values().forEach(views -> views.sort(Comparator.comparing(this::isFreight)));
        completed.sort((a, b) -> a.info().titleText(ClientJournal.CONTEXT).getString()
                .compareToIgnoreCase(b.info().titleText(ClientJournal.CONTEXT).getString()));
    }

    private boolean inStory(QuestView view) {
        return story.present() && view.dyn().mission() && !view.info().teaser()
                && (view.dyn().status() == QuestStatus.ACTIVE || JournalPages.isOffer(view));
    }

    @Nullable
    private QuestView storyQuest(String id) {
        QuestView own = storyQuests.get(id);
        if (own != null || storyQuests.isEmpty())
            return own;
        QuestView answer = ClientJournal.quest(id);
        return answer == null ? null : answer.info().choice().map(choice -> storyQuests.get(choice.id())).orElse(null);
    }

    private List<QuestView> storyQuests(List<String> ids) {
        return ids.stream().map(this::storyQuest).filter(java.util.Objects::nonNull).distinct().toList();
    }

    @Nullable
    String defaultQuest() {
        if (albumMode)
            return album.pages().isEmpty() ? albumQuests.keySet().stream().findFirst().orElse(null) : album.pages().get(0).id();
        if (!storyQuests.isEmpty())
            return storyQuests.values().stream().filter(view -> view.dyn().status() == QuestStatus.ACTIVE).findFirst()
                    .orElse(storyQuests.values().iterator().next()).id();
        String giver = defaultGiver();
        return firstQuest(giver == null ? completed : groups.get(giver));
    }

    void reveal(QuestView view) {
        if (albumMode) {
            AlbumView.Page page = album.pageWithPiece(view.id());
            if (page != null)
                JournalMemory.closedAlbumPages.remove(page.id());
            return;
        }
        if (isDone(view)) {
            JournalMemory.completedOpen = true;
            JournalMemory.openDoneGivers.add(groupKey(view));
        } else if (!inStory(view) && partOf(view) != Part.EVENTS && partOf(view) != Part.FINDS) {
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
        for (StoryView.Part part : story.parts())
            if ((part.quests().contains(view.id()) || storyQuests(part.quests()).contains(view)) && !missionOpen("story:", part, !part.done()))
                {
                String key = "story:" + part.title().key();
                if (!JournalMemory.flippedMissions.remove(key))
                    JournalMemory.flippedMissions.add(key);
            }
    }

    @Nullable
    private String defaultGiver() {
        List<String> order = giverOrder();
        for (String key : order)
            if (active(key) > 0)
                return key;
        return order.isEmpty() ? null : order.get(0);
    }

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

    private static int compareParts(String a, String b) {
        if (Part.ofKey(a) != Part.ofKey(b))
            return Part.ofKey(a).compareTo(Part.ofKey(b));
        if (isTrade(a) != isTrade(b))
            return isTrade(a) ? -1 : 1;
        if (giverOf(a).equals(OTHER) != giverOf(b).equals(OTHER))
            return giverOf(a).equals(OTHER) ? 1 : -1;
        return 0;
    }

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

    private List<ScrollList.Row> rows() {
        if (albumMode)
            return albumRows();
        boolean pinnedOnly = JournalMemory.pinnedOnly;
        boolean searching = !query.isEmpty() || pinnedOnly;
        List<ScrollList.Row> rows = new ArrayList<>();
        guideRows(rows, searching, pinnedOnly);
        storyRows(rows, searching, pinnedOnly);
        eventRows(rows, searching, pinnedOnly);
        findRows(rows, searching, pinnedOnly);
        collectionRows(rows, pinnedOnly);
        tradeRows(rows, searching, pinnedOnly);
        Component part = null;
        for (String giver : giverOrder()) {
            if (Part.ofKey(giver) == Part.GUIDE || Part.ofKey(giver) == Part.EVENTS || Part.ofKey(giver) == Part.FINDS
                    || isTrade(giver))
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
        if (!pinnedOnly)
            completedRows(rows, searching);
        if (rows.isEmpty())
            rows.addAll(Rows.wrap(font, Component.translatable(pinnedOnly && query.isEmpty() ? "frontier_quests.gui.pinned.none"
                            : searching ? "frontier_quests.gui.search.none" : "frontier_quests.gui.no_givers")
                    .withStyle(ChatFormatting.GRAY), list.width() - 6, 3, null));
        return rows;
    }

    private void guideRows(List<ScrollList.Row> rows, boolean searching, boolean pinnedOnly) {
        List<QuestView> pages = inPart(Part.GUIDE, searching, pinnedOnly);
        if (pages.isEmpty())
            return;
        rows.add(Rows.header(Part.GUIDE.title(), Rows.GOLD, null, null));
        pages.stream().sorted(Comparator.comparingInt(view -> view.info().guide()))
                .forEach(view -> rows.add(questRow(view, 1)));
    }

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

    void markSeen(String id) {
        AlbumView.Page page = pageOf(id);
        if (page != null)
            JournalMemory.seen(page);
    }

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
        boolean busy = n > 0 || groups.getOrDefault(giver, List.of()).stream()
                .anyMatch(view -> view.dyn().status() == QuestStatus.ACTIVE || JournalPages.isOffer(view));
        Component label = Component.literal(open ? "▾ " : "▸ ").append(giverLabel(giver));
        return Rows.treeEntry(font, label, busy ? Rows.TEXT : Rows.MUTED, false, face(giver), n > 0 ? String.valueOf(n) : null, null,
                giverLabel(giver), list.width(), 0, () -> toggle(JournalMemory.openGivers, giver, searching));
    }

    private void toggle(java.util.Set<String> open, String key, boolean searching) {
        if (searching)
            return;
        if (!open.remove(key))
            open.add(key);
        refresh(false);
    }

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
                if (view.info().teaser() && !view.info().subtitle().isEmpty())
                    rows.addAll(Rows.wrap(font, Component.empty().append(view.info().subtitleText(ClientJournal.CONTEXT))
                            .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC), list.width() - 6, 2 * INDENT + 4, null));
            }
    }

    private void completedRows(List<ScrollList.Row> rows, boolean searching) {
        int start = rows.size();
        completedSection(rows, searching);
        if (start == 0 || rows.size() == start)
            return;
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
            if (!searching && talk)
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

    private boolean isFreight(QuestView view) {
        TradesView.Entry trade = trades.withQuest(view.id());
        return trade != null && trade.freight().contains(view.id());
    }

    private static final int WAITING = 2;

    private int tradeRank(TradesView.Entry trade) {
        if (underWay(trade) > 0)
            return 0;
        return switch (trade.step().kind()) {
            case TALK, FINISH -> 1;
            case WAIT, NOTHING, NONE -> WAITING;
            case DONE -> 3;
        };
    }

    private int underWay(TradesView.Entry trade) {
        return active(Part.WORK.key(TRADE + trade.id())) + (int) inStory(trade).stream().filter(view -> view.dyn().status() == QuestStatus.ACTIVE).count() + inPart(Part.EVENTS, trade).size()
                + inPart(Part.FINDS, trade).size();
    }

    private static Component tradeName(TradesView.Entry trade) {
        return Component.literal(Texts.translate(trade.key(), trade.english()));
    }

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

    private List<QuestView> inStory(TradesView.Entry trade) {
        return storyQuests(trade.quests());
    }

    private List<QuestView> inPart(Part part, TradesView.Entry trade) {
        return inPart(part, false, false).stream().filter(view -> trade.quests().contains(view.id())).toList();
    }

    private void elsewhereRows(List<ScrollList.Row> rows, TradesView.Entry trade) {
        inStory(trade).forEach(view -> rows.add(elsewhereRow("frontier_quests.gui.trade.in_story", view)));
        inPart(Part.EVENTS, trade).forEach(view -> rows.add(elsewhereRow("frontier_quests.gui.trade.in_events", view)));
        inPart(Part.FINDS, trade).forEach(view -> rows.add(elsewhereRow("frontier_quests.gui.trade.in_finds", view)));
    }

    private ScrollList.Row elsewhereRow(String key, QuestView view) {
        Component label = Component.translatable(key, view.info().titleText(ClientJournal.CONTEXT));
        return Rows.treeEntry(font, label, view.dyn().mission() ? Rows.GOLD : Rows.TEXT, false, null, null, null, label, list.width(), INDENT,
                () -> onSelect.accept(view.id()));
    }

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
                            if (!first.info().collection())
                                onSelect.accept(step.quest());
                        }));
            }
            case WAIT -> rows.add(quietRow(Component.translatable("frontier_quests.gui.trade.wait", step.chapter())));
            case NOTHING -> rows.add(quietRow(Component.translatable("frontier_quests.gui.trade.nothing")));
            case NONE, DONE -> { }
        }
    }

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

    private static CollectionShelves.Cell cell(String id, @Nullable QuestView piece, boolean match, String icon) {
        if (piece == null)
            return new CollectionShelves.Cell(id, greyIcon(icon), CollectionShelves.State.EMPTY, null, false);
        QuestStatus status = piece.dyn().status();
        CollectionShelves.State state = piece.info().teaser() ? CollectionShelves.State.EMPTY
                : status == QuestStatus.COMPLETED ? CollectionShelves.State.SHELVED
                : status == QuestStatus.ACTIVE ? CollectionShelves.State.FOUND : CollectionShelves.State.EMPTY;
        ItemStack shown = state == CollectionShelves.State.EMPTY && piece.info().icon().isEmpty() ? greyIcon(icon) : piece.info().icon();
        return new CollectionShelves.Cell(id, shown, state, piece.info().titleText(ClientJournal.CONTEXT), match);
    }

    private static ItemStack greyIcon(String icon) {
        ResourceLocation key = icon.isEmpty() ? null : ResourceLocation.tryParse(icon);
        return key == null ? ItemStack.EMPTY
                : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(key).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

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
            if (!open) {
                shown.addAll(part.quests());
                storyQuests(part.quests()).forEach(view -> shown.add(view.id()));
                continue;
            }
            for (String giver : part.givers())
                rows.add(nextStepRow(giver, depth));
            for (QuestView view : storyQuests(part.quests()))
                if (shown.add(view.id()))
                    rows.add(questRow(view, depth));
            for (String id : part.quests())
                if (done.containsKey(id) && shown.add(id))
                    rows.add(questRow(done.get(id), depth));
        }
        for (QuestView view : storyQuests.values())
            if (shown.add(view.id()))
                rows.add(questRow(view, 1));
        pastRows(rows);
    }

    private static Component chapterLabel(StoryView.Title chapter) {
        String title = Texts.translate(chapter.key(), chapter.english());
        return chapter.number() == 0 ? Component.translatable("frontier_quests.gui.story.prologue", title)
                : Component.translatable("frontier_quests.gui.story.chapter", chapter.number(), title);
    }

    private static boolean missionOpen(String where, StoryView.Part part, boolean byDefault) {
        return byDefault != JournalMemory.flippedMissions.contains(where + part.title().key());
    }

    private ScrollList.Row missionRow(String where, StoryView.Part part, boolean open, int indent) {
        Component title = Component.literal(Texts.translate(part.title().key(), part.title().english()));
        Component label = Component.literal(open ? "▾ " : "▸ ").append(part.done() ? Component.literal("✔ ").append(title) : title);
        long toDo = storyQuests(part.quests()).size();
        return Rows.treeEntry(font, label, part.done() ? Rows.MUTED : Rows.TEXT, false, null, toDo > 0 ? String.valueOf(toDo) : null, null, title,
                list.width(), indent, () -> toggle(JournalMemory.flippedMissions, where + part.title().key(), false));
    }

    private ScrollList.Row nextOfferRow(String giver, int depth) {
        Component label = Component.translatable("frontier_quests.gui.story.next_offer");
        return Rows.treeEntry(font, label, Rows.GOLD, false, null, null, null, label, list.width(), depth * INDENT,
                () -> java.util.stream.Stream.concat(storyQuests.values().stream(), groups.values().stream().flatMap(List::stream))
                        .filter(view -> isOfferOf(view, giver)).findFirst().ifPresent(view -> onOpen.accept(view.id())));
    }

    private ScrollList.Row nextStepRow(String giver, int depth) {
        if (ClientJournal.journalGivers().has(giver))
            return nextOfferRow(giver, depth);
        Component name = ClientJournal.giverName(giver);
        Component label = Component.translatable("frontier_quests.gui.story.next_step", name);
        ResourceLocation skin = ClientJournal.giverSkin(giver);
        return Rows.treeEntry(font, label, Rows.GOLD, false, skin == null ? null : new Rows.Face(skin, ItemStack.EMPTY),
                null, null, label, list.width(), depth * INDENT, () -> {});
    }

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

    private String searchable(QuestView view) {
        return searchText.computeIfAbsent(view.id(), id -> {
            QuestInfo info = view.info();
            StringBuilder text = new StringBuilder(info.titleText(ClientJournal.CONTEXT).getString());
            if (!info.teaser()) {
                text.append('\n').append(info.subtitleText(ClientJournal.CONTEXT).getString())
                        .append('\n').append(info.descriptionText(ClientJournal.CONTEXT).getString());
                for (int i = 0, shown = info.shownTasks(view.dyn()); i < shown; i++)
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
        } else if (JournalPages.isOffer(view)) {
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
