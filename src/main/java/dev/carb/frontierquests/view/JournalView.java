package dev.carb.frontierquests.view;

import dev.carb.frontierquests.api.GiverInfo;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestState;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.progress.StoryProgress;
import dev.carb.frontierquests.api.view.QuestDyn;
import dev.carb.frontierquests.runtime.Joining;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.chat.Component;
import dev.carb.frontierquests.api.view.JournalGivers;
import dev.carb.frontierquests.runtime.JournalCounter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.api.view.StoryView;
import dev.carb.frontierquests.api.view.TradesView;
import dev.carb.frontierquests.api.view.AlbumView;
import dev.carb.frontierquests.api.view.HappeningsView;

/**
 * What a player's journal shows, in quest book order:
 * <ul>
 *   <li>the quests they have ACTIVE, and those they COMPLETED (a repeatable carries the wait until it is offered again);</li>
 *   <li>a greyed <em>preview</em> (title only) of each quest with {@code preview: true} that is not theirs yet, if
 *       its giver is one they know (they have an active or completed quest of that giver);</li>
 *   <li>the album: every piece not yet theirs of a collection they opened ({@link QuestBook#albums}), greyed with its
 *       subtitle; where to look for it is the page's hint ({@link AlbumView.Page#hints}).</li>
 * </ul>
 * The offers of an NPC are not here: they live in the NPC window, where the player reads and takes them. Two kinds of
 * offers are in the journal: those of a giver with no NPC ({@link GiverInfo#inJournal}), in front and never the ones
 * waiting, since the journal is its window ({@code journalGivers}); and the shared quests a companion has under way,
 * which the player can join from here ({@link Joining}, {@code QuestDyn#takenBy}). {@code pins} are the pinned quests that are
 * still active: the missions of the story first (the main ones without a story file), each group in the order it was
 * pinned. {@code story}: the story part ({@link StoryViews}), {@link StoryView#NONE} without a story file.
 * {@code trades}: the trades met, each with its next step ({@link TradesViews}).
 * {@code happenings}: the events of the town and what the player came upon ({@link HappeningsViews}).
 * {@code album}: the pages of the Album the player opened ({@link AlbumView}), the collections out of the quest book.
 */
public record JournalView(List<QuestView> quests, List<String> pins, Map<String, Component> givers,
                          Map<String, ResourceLocation> skins, StoryView story, AlbumView album, TradesView trades, HappeningsView happenings,
                          JournalGivers journalGivers) {

    public static JournalView of(ServerPlayer player) {
        QuestProgress progress = QuestProgress.get(player.server);
        List<String> stored = progress.pins(player.getUUID());
        QuestBook book = Quests.book();
        List<Quest> all = List.copyOf(book.quests());
        QuestStatus[] statuses = new QuestStatus[all.size()];
        Map<Quest, QuestStatus> raw = new java.util.IdentityHashMap<>(all.size());
        Set<String> known = new HashSet<>();
        Set<String> offers = journalOffers(player, book);
        Map<String, List<String>> joinable = Joining.offers(player);
        offers.addAll(joinable.keySet());
        for (int i = 0; i < all.size(); i++) {
            Quest quest = all.get(i);
            QuestState state = progress.state(player.getUUID(), quest.id());
            QuestStatus status = QuestStates.status(player, progress, quest);
            raw.put(quest, status);
            // a repeatable that can be done again reads OFFERED, but it is in the journal as a completed quest
            if (status == QuestStatus.OFFERED && state != null && state.isCompleted() && !offers.contains(quest.id()))
                status = QuestStatus.COMPLETED;
            if (joinable.containsKey(quest.id()))    // open to join even when the player's own progress does not offer it
                status = QuestStatus.OFFERED;
            statuses[i] = status;
            if (status == QuestStatus.ACTIVE || status == QuestStatus.COMPLETED)
                quest.giver().ifPresent(known::add);
        }
        Set<String> teased = new HashSet<>();
        List<QuestView> out = new ArrayList<>();
        List<String> pins = new ArrayList<>();
        List<String> ready = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            Quest quest = all.get(i);
            QuestStatus status = statuses[i];
            if (quest.hidden())          // an inner step: never in the journal
                continue;
            if (status == QuestStatus.ACTIVE && JournalCounter.ready(player, quest))
                ready.add(quest.id());
            if (status == QuestStatus.ACTIVE || status == QuestStatus.COMPLETED || status == QuestStatus.OFFERED && offers.contains(quest.id())) {
                QuestDyn dyn = QuestViews.dyn(player, quest, status, stored);
                if (joinable.containsKey(quest.id()))
                    dyn = dyn.joinableWith(joinable.get(quest.id()), StoryProgress.aheadOf(progress, player.getUUID(), quest));
                out.add(new QuestView(QuestViews.info(player, quest, false), dyn));
            } else if (status != QuestStatus.OFFERED && quest.preview() && quest.giver().filter(known::contains).isPresent() && !teased.contains(quest.id())) {
                out.add(new QuestView(QuestViews.info(quest, true), QuestViews.dyn(player, quest, status, List.of())));
                teased.add(quest.id());
            }
        }
        for (QuestBook.Album album : book.albums())
                if (opened(album, raw))
                    for (Quest piece : album.pieces()) {
                        QuestStatus status = raw.get(piece);
                        if (!had(status) && status != QuestStatus.OFFERED && teased.add(piece.id()))
                            out.add(new QuestView(QuestViews.info(piece, true), QuestViews.dyn(player, piece, status, List.of())));
                    }
        // main quests first on the HUD, the missions with a story file; each group in the order it was pinned
        for (boolean main : new boolean[]{true, false})
            for (String id : stored)
                for (QuestView view : out)
                    if (view.id().equals(id) && view.dyn().status() == QuestStatus.ACTIVE && view.dyn().mission() == main)
                        pins.add(id);
        Map<String, Component> givers = new LinkedHashMap<>();
        Map<String, ResourceLocation> skins = new LinkedHashMap<>();
        Map<String, ItemStack> journalGivers = new LinkedHashMap<>();
        for (GiverInfo giver : Givers.all()) {
            if (giver.inJournal())
                journalGivers.put(giver.id(), giver.icon().orElse(ItemStack.EMPTY));
            givers.put(giver.id(), giver.displayName());
            giver.skin().ifPresent(skin -> skins.put(giver.id(), skin));
        }
        List<QuestView> quests = List.copyOf(out);
        return new JournalView(quests, List.copyOf(pins), givers, skins, StoryViews.of(player, quests),
                album(player, book, raw), TradesViews.of(player, quests, raw), HappeningsViews.of(player, quests),
                new JournalGivers(journalGivers, List.copyOf(ready)));
    }

    /** What the givers of the journal have in front for the player. */
    private static Set<String> journalOffers(ServerPlayer player, QuestBook book) {
        Set<String> out = new HashSet<>();
        for (String giver : book.givers())
            if (Givers.inJournal(giver))
                for (Quest quest : QuestStates.offered(player, giver))
                    if (JournalCounter.offers(player, quest))
                        out.add(quest.id());
        return out;
    }

    /**
     * The Album: the pages opened, in book order, each with its pieces, its giver,
     * whether it is full and waits to be shown, and whether it was shown.
     */
    private static AlbumView album(ServerPlayer player, QuestBook book, Map<Quest, QuestStatus> raw) {
        List<AlbumView.Page> pages = new ArrayList<>();
        for (QuestBook.Album album : book.albums()) {
            if (!opened(album, raw))
                continue;
            Quest page = album.collector();
            QuestStatus status = raw.get(page);
            boolean full = status == QuestStatus.ACTIVE && QuestStates.areTasksDone(player.server, player.getUUID(), page);
            // the curiosity of a piece travels only once it is on the shelf: nothing of a missing piece reaches the client
            List<String> facts = album.pieces().stream()
                    .map(piece -> raw.get(piece) == QuestStatus.COMPLETED ? piece.fact() : "").toList();
            // where to look travels only for a piece still missing: it says no more than its keeper would
            List<String> hints = album.pieces().stream()
                    .map(piece -> had(raw.get(piece)) ? "" : piece.hint()).toList();
            pages.add(new AlbumView.Page(page.id(), page.giver().orElse(""),
                    album.pieces().stream().map(Quest::id).toList(), full, status == QuestStatus.COMPLETED, facts,
                    album.pieces().stream().map(piece -> piece.icon().map(icon -> icon.id().toString()).orElse("")).toList(),
                    hints));
        }
        return pages.isEmpty() ? AlbumView.NONE : new AlbumView(pages);
    }

    /** The player has this quest, under way or done. */
    private static boolean had(QuestStatus status) {
        return status == QuestStatus.ACTIVE || status == QuestStatus.COMPLETED;
    }

    /**
     * A page is open in the Album once the player has its collector: nobody offers it,
     * it opens with the first piece found ({@code runtime/Albums}).
     */
    private static boolean opened(QuestBook.Album album, Map<Quest, QuestStatus> raw) {
        return had(raw.get(album.collector()));
    }
}
