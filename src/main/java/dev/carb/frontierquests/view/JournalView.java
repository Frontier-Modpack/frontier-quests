package dev.carb.frontierquests.view;

import dev.carb.frontierquests.api.GiverInfo;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestState;
import dev.carb.frontierquests.progress.QuestStates;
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
        for (int i = 0; i < all.size(); i++) {
            Quest quest = all.get(i);
            QuestState state = progress.state(player.getUUID(), quest.id());
            QuestStatus status = QuestStates.status(player, progress, quest);
            raw.put(quest, status);
            if (status == QuestStatus.OFFERED && state != null && state.isCompleted() && !offers.contains(quest.id()))
                status = QuestStatus.COMPLETED;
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
            if (quest.hidden())
                continue;
            if (status == QuestStatus.ACTIVE && JournalCounter.ready(player, quest))
                ready.add(quest.id());
            if (status == QuestStatus.ACTIVE || status == QuestStatus.COMPLETED || status == QuestStatus.OFFERED && offers.contains(quest.id())) {
                out.add(new QuestView(QuestViews.info(player, quest, false), QuestViews.dyn(player, quest, status, stored)));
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

    private static Set<String> journalOffers(ServerPlayer player, QuestBook book) {
        Set<String> out = new HashSet<>();
        for (String giver : book.givers())
            if (Givers.inJournal(giver))
                for (Quest quest : QuestStates.offered(player, giver))
                    if (JournalCounter.offers(player, quest))
                        out.add(quest.id());
        return out;
    }

    private static AlbumView album(ServerPlayer player, QuestBook book, Map<Quest, QuestStatus> raw) {
        List<AlbumView.Page> pages = new ArrayList<>();
        for (QuestBook.Album album : book.albums()) {
            if (!opened(album, raw))
                continue;
            Quest page = album.collector();
            QuestStatus status = raw.get(page);
            boolean full = status == QuestStatus.ACTIVE && QuestStates.areTasksDone(player.server, player.getUUID(), page);
            List<String> facts = album.pieces().stream()
                    .map(piece -> raw.get(piece) == QuestStatus.COMPLETED ? piece.fact() : "").toList();
            List<String> hints = album.pieces().stream()
                    .map(piece -> had(raw.get(piece)) ? "" : piece.hint()).toList();
            pages.add(new AlbumView.Page(page.id(), page.giver().orElse(""),
                    album.pieces().stream().map(Quest::id).toList(), full, status == QuestStatus.COMPLETED, facts,
                    album.pieces().stream().map(piece -> piece.icon().map(icon -> icon.id().toString()).orElse("")).toList(),
                    hints));
        }
        return pages.isEmpty() ? AlbumView.NONE : new AlbumView(pages);
    }

    private static boolean had(QuestStatus status) {
        return status == QuestStatus.ACTIVE || status == QuestStatus.COMPLETED;
    }

    private static boolean opened(QuestBook.Album album, Map<Quest, QuestStatus> raw) {
        return had(raw.get(album.collector()));
    }
}
