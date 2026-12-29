package dev.carb.frontierquests.client;

import dev.carb.frontierquests.api.client.HudNotes;
import dev.carb.frontierquests.api.client.JournalTabs;
import dev.carb.frontierquests.client.ui.IconButton;
import dev.carb.frontierquests.api.client.ui.JournalPageScreen;
import dev.carb.frontierquests.api.client.ui.Rows;
import dev.carb.frontierquests.api.client.ui.ScrollList;
import dev.carb.frontierquests.net.JournalActionPackets;
import dev.carb.frontierquests.net.JournalPackets;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.view.QuestView;
import java.util.List;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import dev.carb.frontierquests.api.view.OfferChoices;
import java.util.stream.Stream;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * The Quest Journal. Left: the collapsible quest tree ({@link JournalTree}), with a search box and the pinned counter
 * in the title bar. Right: the selected quest ({@link QuestPagePane}) with the Abandon and checkmark buttons under it;
 * Pin and Share are icons at the right of the title bar. The screen keeps the layout, the selection and the buttons;
 * what is remembered between openings lives in {@link JournalMemory}. Everything is drawn from {@link ClientJournal};
 * the screen rebuilds itself when that changes. The layout follows the window: the tree and the page scroll, nothing
 * is drawn outside the box. While a note of another mod is set {@code only} ({@link HudNotes#only}) the quests tab shows that note alone, as the Journal on the screen does.
 */
@org.jetbrains.annotations.ApiStatus.Internal
public class JournalScreen extends JournalPageScreen {
    private static final int SEARCH_ROW = 16;
    private static final int BAR = 19, GAP = 3, BUTTON_ROW = 24, ICON_BUTTON = 16;
    private static final ResourceLocation PIN_ICON = ResourceLocation.fromNamespaceAndPath("frontier_quests", "journal/pin");
    private static final ResourceLocation SHARE_ICON = ResourceLocation.fromNamespaceAndPath("frontier_quests", "journal/share");

    private @Nullable String selectedQuest;
    /** The selected quest's giver or the completed section opens at the next rebuild. */
    private boolean revealSelected = true;
    private int seenVersion = -1;
    private int ticks;
    private @Nullable String actionsQuest;
    /** The note shown instead of the quests (a fine to pay), or null. */
    private HudNotes.@Nullable Note blocking;

    private int boxX, boxY, boxW, boxH, sepB, pageX;
    private ScrollList tree;
    private QuestPagePane page;
    private IconButton pinButton;
    private static final long DOUBLE_CLICK_MS = 280;
    private String lastClickQuest;
    private long lastClickTime;
    private Button abandonButton;
    private Button checkmarkButton;
    /** Accept and Deliver, only for the quests of a giver with no NPC ({@link JournalPages}). */
    private Button acceptButton;
    private Button deliverButton;
    /** Goes on without the players a shared quest waits for, once confirmed. */
    private Button goAheadButton;
    private IconButton shareButton;
    private EditBox searchBox;
    private @Nullable QuestView sharedView;
    /** The Collections tab: the collections only, as shelves; no pins, no search of quests. */
    private final boolean album;
    private final JournalTree model;
    /** The Album was asked for a page or a piece: its shelf comes into view once, when the screen is laid out. */
    private boolean scrollToShelf;

    /** Forgets the remembered quest and what is open, so another world does not inherit them. */
    public static void forgetMemory() {
        JournalMemory.forget();
    }

    /** Keeps the quest and the scrolling in the statics, and saves them to the file when the journal closes. */
    private void rememberPosition(boolean save) {
        if (sharedView != null || selectedQuest == null || tree == null)
            return;
        if (album) {        // the Album keeps only the page last read; the scroll is the quests tab's
            JournalMemory.lastAlbumQuest = selectedQuest;
            if (save)
                JournalMemory.save();
            return;
        }
        JournalMemory.lastQuest = selectedQuest;
        JournalMemory.treeScroll = tree.scroll();
        JournalMemory.pageScroll = page.list().scroll();
        if (save)
            JournalMemory.save();
    }

    /** The personal journal; without a quest asked for it falls open on the quest, the sections and the scroll last left. */
    public JournalScreen(@Nullable String questId) {
        this(questId, questId != null && inAlbum(questId));     // a link to a piece or a page opens the Album
    }

    /** The journal on its quests tab, or on the Album tab ({@code album}). */
    public JournalScreen(@Nullable String questId, boolean album) {
        super(Component.translatable(album ? "frontier_quests.gui.album" : "frontier_quests.gui.journal"));
        this.album = album;
        this.model = new JournalTree(() -> selectedQuest, this::select, this::goTo, album);
        this.scrollToShelf = album && questId != null;
        JournalMemory.restore();
        JournalMemory.completedOpen = false;   // the completed quests always open folded
        // without a quest the journal reopens on the last one, unless it is done (it would unfold the completed
        // quests again); if it is gone, the usual first quest is chosen
        String last = album ? JournalMemory.lastAlbumQuest : JournalMemory.lastQuest;
        QuestView lastView = last == null || album ? null : ClientJournal.quest(last);
        if (lastView != null && JournalTree.isDone(lastView))
            last = null;
        this.selectedQuest = questId != null ? questId : last;
        // the days of the events move on without a word from the server: it looks again now, and sends only what changed
        PacketDistributor.sendToServer(new JournalPackets.Action(JournalPackets.ActionKind.REFRESH, ""));
    }

    /** A collection quest the journal has: it is read in the Album tab. */
    private static boolean inAlbum(String questId) {
        QuestView view = ClientJournal.quest(questId);
        return view != null && view.info().collection();
    }

    /** Opens the journal, on a quest if given and in the journal. */
    public static void open(@Nullable String questId) {
        Minecraft.getInstance().setScreen(new JournalScreen(questId));
    }

    /** A shared snapshot stays separate from the recipient's own progress and actions. */
    private JournalScreen(QuestView view, Component sender) {
        super(Component.translatable("frontier_quests.gui.shared_journal", sender));
        this.album = false;
        this.model = new JournalTree(() -> selectedQuest, this::select, this::goTo, false);
        this.selectedQuest = view.id();
        this.sharedView = view;
    }

    public static void openShared(QuestView view, Component sender) {
        JournalScreen screen = new JournalScreen(view, sender);
        Minecraft.getInstance().setScreen(screen);
    }

    private @Nullable QuestView view(String id) {
        if (sharedView != null && sharedView.id().equals(id))
            return sharedView;
        QuestView quest = ClientJournal.quest(id);
        return quest != null ? quest : JournalPages.choice(id).map(OfferChoices.Group::page).orElse(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void initPage() {
        rememberPosition(false);   // a resize rebuilds the widgets: the scroll is put back at the end
        blocking = sharedView == null ? HudNotes.only().orElse(null) : null;
        boxW = Math.min(width - 12, 720);
        boxH = Math.min(height - 12, 420);
        boxX = (width - boxW) / 2;
        boxY = (height - boxH) / 2;
        int top = boxY + BAR + 2 + (sharedView == null ? JournalTabs.HEIGHT : 0);
        if (sharedView == null)
            for (Button tab : JournalTabs.buttons(album ? JournalTabs.ALBUM_ID : JournalTabs.QUESTS_ID, boxX + 4, boxY + BAR + 1, boxW - 8))
                addRenderableWidget(tab);
        int bottom = boxY + boxH - 5;
        int leftW = Math.max(80, boxW * (album ? 42 : 32) / 100);   // the Collections tab: room for the shelves
        int rightW = boxW - 8 - leftW - GAP;
        if (rightW < 80) {
            // a very small window: the tree and the page share what there is
            int room = boxW - 8 - GAP;
            leftW = room * 35 / 100;
            rightW = room - leftW;
        }
        int leftX = boxX + 4;
        int rightX = leftX + leftW + GAP;
        pageX = rightX;
        int h = bottom - top;
        sepB = rightX - 2;
        tree = new ScrollList(leftX, top, leftW, h);
        model.attach(font, tree);
        // the search sits in the title bar, between the title and the pinned counter
        String pinsText = Component.translatable("frontier_quests.gui.pinned", ClientJournal.pins().size(), QuestProgress.MAX_PINS).getString();
        int barRight = boxX + boxW - 3 - ICON_BUTTON - 2 - ICON_BUTTON - 2 - 5 - font.width(pinsText) - 8;
        int searchX = boxX + 6 + font.width(title.getString()) + 10;
        int searchW = Math.min(150, barRight - searchX);
        searchBox = addRenderableWidget(new EditBox(font, searchX, boxY + (BAR - 1 - (SEARCH_ROW - 2)) / 2, Math.max(40, searchW), SEARCH_ROW - 2,
                Component.translatable("frontier_quests.gui.search")));
        searchBox.visible = sharedView == null && blocking == null;
        searchBox.setHint(Component.translatable("frontier_quests.gui.search").withStyle(ChatFormatting.DARK_GRAY));
        searchBox.setMaxLength(60);
        searchBox.setValue(model.query());
        searchBox.setResponder(model::setQuery);
        page = new QuestPagePane(rightX, top, rightW, h, this::goTo);
        page.setOnCheckmark(task -> checkmark());
        page.setSnapshot(sharedView != null);

        // Pin and Share: small icons at the right of the title bar, so the page keeps its height
        int iconY = boxY + (BAR - 1 - ICON_BUTTON) / 2;
        shareButton = addRenderableWidget(new IconButton(boxX + boxW - 3 - ICON_BUTTON, iconY, ICON_BUTTON, SHARE_ICON,
                Component.translatable("frontier_quests.gui.share"),
                b -> PacketDistributor.sendToServer(new JournalPackets.Action(JournalPackets.ActionKind.SHARE, selectedQuest))));
        shareButton.setTooltip(Tooltip.create(Component.translatable("frontier_quests.gui.share.tooltip")));
        pinButton = addRenderableWidget(new IconButton(shareButton.getX() - 2 - ICON_BUTTON, iconY, ICON_BUTTON, PIN_ICON,
                Component.translatable("frontier_quests.gui.pin"), b -> togglePin()));
        abandonButton = addRenderableWidget(Button.builder(Component.translatable("frontier_quests.gui.abandon"), b -> confirmAbandon())
                .bounds(rightX, bottom - 20, rightW, 20).build());
        checkmarkButton = addRenderableWidget(Button.builder(Component.translatable("frontier_quests.gui.checkmark"), b -> checkmark())
                .bounds(rightX, bottom - 20, rightW, 20).build());
        acceptButton = addRenderableWidget(Button.builder(Component.translatable("frontier_quests.gui.accept"),
                b -> accept()).bounds(rightX, bottom - 20, rightW, 20).build());
        deliverButton = addRenderableWidget(Button.builder(Component.translatable("frontier_quests.gui.deliver"),
                b -> send(JournalPackets.ActionKind.DELIVER, selectedQuest)).bounds(rightX, bottom - 20, rightW, 20).build());
        goAheadButton = addRenderableWidget(Button.builder(Component.translatable("frontier_quests.gui.go_ahead"),
                b -> confirmGoAhead()).bounds(rightX, bottom - 20, rightW, 20).build());
        actionsQuest = null;
        rebuildAll(true);
        // the scroll belongs to the remembered quest; any other quest (a link, a new one) shows from the top
        if (sharedView == null && !album && selectedQuest != null && selectedQuest.equals(JournalMemory.lastQuest)) {
            tree.setScroll(JournalMemory.treeScroll);
            page.list().setScroll(JournalMemory.pageScroll);
        }
        if (scrollToShelf && selectedQuest != null)
            tree.setScroll(model.shelfTop(selectedQuest));
        scrollToShelf = false;
    }

    @Override
    public void removed() {
        rememberPosition(true);
        if (sharedView == null)
            JournalTabs.remember(album ? JournalTabs.ALBUM_ID : JournalTabs.QUESTS_ID);
    }

    @Override
    public void tick() {
        ticks++;
        if (sharedView == null && !Objects.equals(blocking, HudNotes.only().orElse(null))) {
            rebuildWidgets();       // the fine was set or paid while the journal was open
            return;
        }
        if (seenVersion != ClientJournal.version())
            rebuildAll(false);
        else if (ticks % 10 == 0 && selectedQuest != null) {
            QuestView view = view(selectedQuest);
            if (view != null && ticks % 20 == 0 && view.dyn().repeatWait() > 0)
                page.show(view); // the countdown
            if (view != null && deliverButton.visible)
                deliverButton.active = JournalPages.canHandIn(view);    // what the player carries may have changed
        }
    }

    // --- content ---

    /** A quest row was clicked in the tree. */
    private void select(String questId) {
        long now = System.currentTimeMillis();
        boolean doubleClick = questId.equals(lastClickQuest) && now - lastClickTime <= DOUBLE_CLICK_MS;
        lastClickQuest = doubleClick ? null : questId;
        lastClickTime = now;
        selectedQuest = questId;
        model.refresh(false);
        showPage(true);
        if (doubleClick && sharedView == null)
            doublePin(questId);
    }

    /** A double click on an active quest pins it, another one unpins it; a different sound for each, no message. */
    private void doublePin(String questId) {
        QuestView view = view(questId);
        if (view == null || view.info().teaser() || view.dyn().status() != QuestStatus.ACTIVE)
            return;
        if (view.info().fixed() || view.info().collection())   // the Album is never on the HUD
            return;
        boolean pinned = ClientJournal.isPinned(questId);
        if (!pinned && ClientJournal.pins().size() >= QuestProgress.MAX_PINS)
            return;
        PacketDistributor.sendToServer(new JournalPackets.Action(pinned ? JournalPackets.ActionKind.UNPIN : JournalPackets.ActionKind.PIN, questId));
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(
                pinned ? SoundEvents.UI_BUTTON_CLICK : SoundEvents.NOTE_BLOCK_CHIME, pinned ? 0.8f : 1.4f));
    }

    private void rebuildAll(boolean resetScroll) {
        seenVersion = ClientJournal.version();
        boolean selectedWasCompleted = model.wasCompleted(selectedQuest);
        boolean selectedWasJoinable = model.wasJoinable(selectedQuest);
        // an answer of an open choice is read on the page of the choice
        if (sharedView == null && selectedQuest != null)
            selectedQuest = OfferChoices.of(ClientJournal.quests(), selectedQuest).map(OfferChoices.Group::id).orElse(selectedQuest);
        model.load(sharedView == null ? JournalPages.withChoices(ClientJournal.quests()) : List.of(sharedView),
                sharedView == null ? ClientJournal.story() : dev.carb.frontierquests.api.view.StoryView.NONE,
                sharedView == null ? ClientJournal.album() : dev.carb.frontierquests.api.view.AlbumView.NONE,
                sharedView == null ? ClientJournal.trades() : dev.carb.frontierquests.api.view.TradesView.NONE,
                sharedView == null ? ClientJournal.happenings() : dev.carb.frontierquests.api.view.HappeningsView.NONE);

        // each tab reads its own: the quests tab never selects a collection, the Album nothing else
        if (selectedQuest == null || view(selectedQuest) == null
                || sharedView == null && view(selectedQuest).info().collection() != album)
            selectedQuest = model.defaultQuest();
        QuestView selected = selectedQuest == null ? null : view(selectedQuest);
        if (revealSelected || selected != null && (selectedWasCompleted != JournalTree.isDone(selected)
                || selectedWasJoinable && !selected.dyn().joinable())) {      // joined: it moved to its giver
            revealSelected = false;
            if (selected != null)
                model.reveal(selected);
        }

        model.refresh(resetScroll);
        showPage(resetScroll);
    }

    private void showPage(boolean resetScroll) {
        QuestView view = selectedQuest == null ? null : view(selectedQuest);
        boolean received = sharedView == null && view != null && !view.info().teaser()
                && (view.dyn().status() == QuestStatus.ACTIVE || view.dyn().status() == QuestStatus.COMPLETED);
        boolean buttons = received && view.dyn().status() == QuestStatus.ACTIVE;
        shareButton.visible = received && !album;
        pinButton.visible = buttons && !view.info().fixed() && !album;      // a fixed quest stays pinned; the Album never
        abandonButton.visible = buttons && view.info().abandonable(view.dyn());
        int checkmark = buttons ? checkmarkTask(view) : -1;
        checkmarkButton.visible = checkmark >= 0;
        OfferChoices.Group choice = sharedView != null || view == null ? null : JournalPages.choice(view.id()).orElse(null);
        acceptButton.visible = sharedView == null && view != null && choice == null && JournalPages.isOffer(view);
        if (acceptButton.visible)
            acceptButton.setMessage(Component.translatable(view.dyn().joinable() ? "frontier_quests.gui.join" : "frontier_quests.gui.accept"));
        deliverButton.visible = buttons && JournalPages.handedInHere(view);
        if (deliverButton.visible) {
            deliverButton.setMessage(Component.translatable(JournalPages.hasDelivery(view) ? "frontier_quests.gui.deliver" : "frontier_quests.gui.complete"));
            deliverButton.active = JournalPages.canHandIn(view);
        }
        goAheadButton.visible = buttons && view.dyn().canGoAhead();
        if (buttons) {
            boolean pinned = ClientJournal.isPinned(view.id());
            pinButton.setMessage(Component.translatable(pinned ? "frontier_quests.gui.unpin" : "frontier_quests.gui.pin"));
            pinButton.setSelected(pinned);
            boolean full = !pinned && ClientJournal.pins().size() >= QuestProgress.MAX_PINS;
            pinButton.active = !full;
            pinButton.setTooltip(Tooltip.create(full
                    ? Component.translatable("frontier_quests.gui.pin_full", QuestProgress.MAX_PINS)
                    : Component.translatable(pinned ? "frontier_quests.gui.unpin.tooltip" : "frontier_quests.gui.pin.tooltip")));
        }
        if (blocking != null)       // a fine to pay: none of the quest buttons
            shareButton.visible = pinButton.visible = abandonButton.visible = checkmarkButton.visible
                    = acceptButton.visible = deliverButton.visible = goAheadButton.visible = false;
        // the buttons that are there share the row under the page, Abandon last; no row when none is
        ScrollList list = page.list();
        int x = pageX;
        List<Button> row = Stream.of(acceptButton, deliverButton, checkmarkButton, goAheadButton, abandonButton).filter(b -> b.visible).toList();
        for (int i = 0; i < row.size(); i++) {
            int width = (list.width() - (row.size() - 1) * 3) / row.size();
            row.get(i).setX(x + i * (width + 3));
            row.get(i).setWidth(width);
        }
        int top = boxY + BAR + 2 + (sharedView == null ? JournalTabs.HEIGHT : 0);
        int h = boxY + boxH - 5 - top - (row.isEmpty() ? 0 : BUTTON_ROW);
        page.setBounds(x, top, list.width(), h);
        if (choice != null)
            page.showChoice(choice, this::chooseAnswer);
        else
            page.show(view);
        if (album && view != null)
            model.markSeen(view.id());
        String requested = received && blocking == null ? selectedQuest : null;
        if (!Objects.equals(actionsQuest, requested)) {
            actionsQuest = requested;
            page.setActions(List.of());
            if (requested != null)
                PacketDistributor.sendToServer(new JournalActionPackets.Request(requested));
        }
    }

    public static void receiveActions(JournalActionPackets.Response packet) {
        var screen = Minecraft.getInstance().screen;
        if (screen instanceof JournalScreen journal && journal.sharedView == null
                && packet.quest().equals(journal.actionsQuest))
            journal.page.setActions(packet.actions());
    }

    /** A quest link or an opened quest: select it if the journal has it. */
    private void goTo(String questId) {
        if (sharedView != null) {
            if (ClientJournal.quest(questId) != null)
                open(questId);
            return;
        }
        QuestView view = view(questId);
        if (view == null || view.info().teaser())
            return;
        if (view.info().collection() != album) {     // a link from a quest to a piece of the Album, or back: the other tab
            Minecraft.getInstance().setScreen(new JournalScreen(questId, view.info().collection()));
            return;
        }
        selectedQuest = questId;
        revealSelected = true;
        rebuildAll(true);
    }

    // --- buttons ---

    /** The accept button: a companion's quest is joined, an offer of a giver of the journal accepted. */
    private void accept() {
        QuestView view = selectedQuest == null ? null : view(selectedQuest);
        if (view != null)
            send(view.dyn().joinable() ? JournalPackets.ActionKind.JOIN : JournalPackets.ActionKind.ACCEPT, selectedQuest);
    }

    private static void send(JournalPackets.ActionKind kind, @Nullable String questId) {
        if (questId != null)
            PacketDistributor.sendToServer(new JournalPackets.Action(kind, questId));
    }

    /** An answer of a choice: accepting it is choosing it; its page takes the place of the choice's. */
    private void chooseAnswer(String questId) {
        send(JournalPackets.ActionKind.ACCEPT, questId);
        selectedQuest = questId;
    }

    private void togglePin() {
        if (selectedQuest == null)
            return;
        boolean pinned = ClientJournal.isPinned(selectedQuest);
        PacketDistributor.sendToServer(new JournalPackets.Action(pinned ? JournalPackets.ActionKind.UNPIN : JournalPackets.ActionKind.PIN, selectedQuest));
    }

    private int checkmarkTask(QuestView view) {
        return view.info().availableCheckmark(view.dyn());
    }

    private void checkmark() {
        QuestView view = selectedQuest == null ? null : view(selectedQuest);
        int task = view == null ? -1 : checkmarkTask(view);
        if (task >= 0)
            PacketDistributor.sendToServer(new JournalPackets.Action(JournalPackets.ActionKind.CHECKMARK, view.id(), task));
    }

    private void confirmAbandon() {
        QuestView view = selectedQuest == null ? null : view(selectedQuest);
        if (view == null || minecraft == null)
            return;
        String id = view.id();
        Component title = view.info().titleText(ClientJournal.CONTEXT);
        minecraft.setScreen(new ConfirmScreen(yes -> {
            minecraft.setScreen(this);
            if (yes)
                PacketDistributor.sendToServer(new JournalPackets.Action(JournalPackets.ActionKind.ABANDON, id));
        }, Component.translatable("frontier_quests.gui.abandon.title"),
                Component.translatable("frontier_quests.gui.abandon.message", title)));
    }

    /** Asks before going on without those missing, by name: it holds for everybody until the chapter ends. */
    private void confirmGoAhead() {
        QuestView view = selectedQuest == null ? null : view(selectedQuest);
        if (view == null || minecraft == null)
            return;
        String id = view.id();
        minecraft.setScreen(new ConfirmScreen(yes -> {
            minecraft.setScreen(this);
            if (yes)
                send(JournalPackets.ActionKind.GO_AHEAD, id);
        }, Component.translatable("frontier_quests.gui.go_ahead.title"),
                Component.translatable("frontier_quests.gui.go_ahead.message", String.join(", ", view.dyn().waiting()))));
    }

    // --- input ---

    @Override
    protected boolean pageMouseClicked(double mx, double my, int button) {
        if (blocking != null)
            return super.pageMouseClicked(mx, my, button);  // only the tabs
        if (sharedView == null && !album && button == 0 && overPins(mx, my)) {
            JournalMemory.pinnedOnly = !JournalMemory.pinnedOnly;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(
                    SoundEvents.UI_BUTTON_CLICK, 1f));
            model.refresh(true);
            return true;
        }
        if (sharedView == null && my >= boxY + BAR && my < boxY + BAR + JournalTabs.HEIGHT)
            return super.pageMouseClicked(mx, my, button);
        if (searchBox.visible && searchBox.isMouseOver(mx, my))
            return super.pageMouseClicked(mx, my, button);
        boolean handled = tree.mouseClicked(mx, my, button) || page.mouseClicked(mx, my, button);
        return handled || super.pageMouseClicked(mx, my, button);
    }

    @Override
    protected boolean pageMouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (blocking != null)
            return super.pageMouseScrolled(mx, my, scrollX, scrollY);
        return tree.mouseScrolled(mx, my, scrollY)
                || page.mouseScrolled(mx, my, scrollY) || super.pageMouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (!searchBox.isFocused() && QuestsClient.OPEN_JOURNAL.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    // --- drawing ---


    /** «Pinned 3/5», underlined while only the pinned quests are listed. */
    private Component pinsLabel() {
        Component label = Component.translatable("frontier_quests.gui.pinned", ClientJournal.pins().size(), QuestProgress.MAX_PINS);
        return JournalMemory.pinnedOnly ? label.copy().withStyle(ChatFormatting.UNDERLINE) : label;
    }

    private int pinsX() {
        return pinButton.getX() - 5 - font.width(pinsLabel());
    }

    private boolean overPins(double mx, double my) {
        int x = pinsX();
        return mx >= x - 2 && mx < x + font.width(pinsLabel()) + 2 && my >= boxY + 3 && my < boxY + 15;
    }

    /** The box and its columns go in the background layer, so the buttons draw on top of them. */
    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partialTick) {
        super.renderBackground(g, mx, my, partialTick);
        g.fill(boxX, boxY, boxX + boxW, boxY + boxH, 0xF0201810);
        g.renderOutline(boxX, boxY, boxW, boxH, 0xFF8B6B3D);
        g.drawString(font, sharedView == null ? title.getString() : font.plainSubstrByWidth(title.getString(), boxW - 12),
                boxX + 6, boxY + 5, Rows.GOLD, false);
        if (sharedView == null && blocking == null && !album) {
            Component pins = pinsLabel();
            int px = pinsX();
            boolean over = overPins(mx, my);
            g.drawString(font, pins, px, boxY + 5, JournalMemory.pinnedOnly ? Rows.GOLD : over ? Rows.TEXT : Rows.MUTED, false);
            if (over)
                setTooltipForNextRenderPass(Component.translatable(JournalMemory.pinnedOnly ? "frontier_quests.gui.pinned.all" : "frontier_quests.gui.pinned.only"));
        }
        g.fill(boxX + 2, boxY + BAR - 1, boxX + boxW - 2, boxY + BAR, 0xFF4A3A22);
        int top = boxY + BAR + 2 + (sharedView == null ? JournalTabs.HEIGHT : 0);
        int bottom = boxY + boxH - 5;
        if (blocking != null) {
            drawBlocking(g, top, bottom);
            return;
        }
        g.fill(sepB, top, sepB + 1, bottom, 0xFF4A3A22);
        tree.render(g, mx, my);
        page.render(g, mx, my);
        if (sharedView == null && !album && ClientJournal.quests().isEmpty()) {
            int y = top + 10;
            for (FormattedCharSequence line : font.split(Component.translatable("frontier_quests.gui.empty").withStyle(ChatFormatting.GRAY),
                    Math.max(40, page.list().width() - 10))) {
                g.drawString(font, line, sepB + 6, y, Rows.MUTED, false);
                y += Rows.LINE;
            }
        }
    }

    /** The note in place of the quests: its title in its colour and its lines, in the middle of the box. */
    private void drawBlocking(GuiGraphics g, int top, int bottom) {
        int wrap = Math.max(40, boxW - 40);
        List<FormattedCharSequence> titleLines = font.split(blocking.title().copy().withStyle(ChatFormatting.BOLD), wrap);
        List<FormattedCharSequence> lines = new java.util.ArrayList<>();
        for (Component line : blocking.lines())
            lines.addAll(font.split(line, wrap));
        int height = (titleLines.size() + lines.size()) * Rows.LINE + (lines.isEmpty() ? 0 : 4);
        int y = top + Math.max(10, (bottom - top - height) / 2);
        for (FormattedCharSequence line : titleLines) {
            g.drawString(font, line, boxX + (boxW - font.width(line)) / 2, y, blocking.color(), false);
            y += Rows.LINE;
        }
        y += 4;
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, boxX + (boxW - font.width(line)) / 2, y, Rows.TEXT, false);
            y += Rows.LINE;
        }
    }
}
