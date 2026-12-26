package dev.carb.frontierquests.net;

import dev.carb.frontierquests.net.JournalPackets.DynEntry;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.view.JournalView;
import dev.carb.frontierquests.api.view.StoryView;
import dev.carb.frontierquests.api.view.TradesView;
import dev.carb.frontierquests.api.view.HappeningsView;
import dev.carb.frontierquests.api.view.QuestDyn;
import dev.carb.frontierquests.api.view.QuestInfo;
import dev.carb.frontierquests.api.view.QuestRef;
import dev.carb.frontierquests.api.view.QuestView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import dev.carb.frontierquests.api.view.JournalGivers;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Keeps each player's client copy of the journal up to date, and only when something they see changed.
 * <ul>
 *   <li>Whatever changes a quest of an owner ({@code QuestStates}: accept, progress, complete, abandon...),
 *       a pin, a reload or a login only <em>marks the player dirty</em> (a set insert);</li>
 *   <li>once per tick the dirty players are flushed: the journal is rebuilt ({@link JournalView}) and compared
 *       with what was last sent; only the differences go out ({@link JournalPackets.Sync}), nothing if there are none.</li>
 * </ul>
 * Server thread only. A player that logs in starts from nothing (the first Sync has {@code reset}). What each client
 * has is kept in memory for the players online, forgotten at logout and when the server stops ({@link #reset}).
 */
public final class JournalSync {
    /** Pages per packet when a whole journal is sent, to stay far under the packet size limit. */
    private static final int BATCH = 24;

    /** What the client of one player has: pages, progress, the titles of linked quests ({@link QuestLinks}), pins. */
    private static final class State {
        final QuestBook book;
        final Map<String, QuestInfo> infos = new HashMap<>();
        final Map<String, QuestDyn> dyns = new HashMap<>();
        final Set<String> refs = new HashSet<>();
        Map<String, Component> givers = null;
        Map<String, ResourceLocation> skins = null;
        List<String> pins = null;
        StoryView story = null;
        dev.carb.frontierquests.api.view.AlbumView album = null;
        TradesView trades = null;
        HappeningsView happenings = null;
        JournalGivers journalGivers = null;

        State(QuestBook book) {
            this.book = book;
        }
    }

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static final Set<UUID> DIRTY = new LinkedHashSet<>();

    private JournalSync() {}

    // --- marking ---

    /** Something the player sees may have changed; they are looked at at the end of this tick. */
    public static void markDirty(ServerPlayer player) {
        DIRTY.add(player.getUUID());
    }

    /** Something changed for a player's progress. */
    public static void markOwner(MinecraftServer server, UUID owner) {
        ServerPlayer self = server.getPlayerList().getPlayer(owner);
        if (self != null)
            markDirty(self);
    }

    /** Everybody online (the quest book was reloaded, a giver was renamed). */
    public static void markAll(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            markDirty(player);
    }

    /** A player logged in: their client has nothing, send everything. */
    public static void onLogin(ServerPlayer player) {
        STATES.remove(player.getUUID());
        markDirty(player);
    }

    /** A player left: what their client had is forgotten. */
    public static void onLogout(ServerPlayer player) {
        STATES.remove(player.getUUID());
        DIRTY.remove(player.getUUID());
    }

    /** The server stopped: forgets every client. */
    public static void reset() {
        STATES.clear();
        DIRTY.clear();
    }

    /** Flushes the players marked dirty. Called once per server tick; a tick with nobody dirty costs an isEmpty. */
    public static void tick(MinecraftServer server) {
        if (DIRTY.isEmpty())
            return;
        List<UUID> ids = List.copyOf(DIRTY);
        DIRTY.clear();
        for (UUID id : ids) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
                flush(player, packet -> Net.send(player, packet));
        }
    }

    /**
     * Sends the titles that {@code <quest:id>} links in the pages of {@code views} need, for pages the player sees
     * outside the journal (the talk window of a giver shows offered quests, which have no journal page). Quests the
     * client already has a page or a title for are skipped. Call before the packet that shows the pages.
     */
    public static void sendRefs(ServerPlayer player, List<QuestView> views) {
        State state = STATES.get(player.getUUID());
        if (state == null || state.book != Quests.book())
            return;
        List<QuestInfo> infos = new ArrayList<>(views.size());
        for (QuestView view : views)
            infos.add(view.info());
        List<QuestRef> refs = QuestLinks.newRefs(infos, state.infos.keySet(), state.refs);
        if (!refs.isEmpty())
            Net.send(player, new JournalPackets.Sync(false, List.of(), List.of(), List.of(), Optional.empty(), Optional.empty(),
                    Optional.empty(), refs));
    }

    // --- the diff ---

    /**
     * Compares the player's journal with what their client has and hands the packets that bring it up to date to
     * {@code out}. Returns whether anything was sent. Public so that tests can read the packets.
     */
    public static boolean flush(ServerPlayer player, Consumer<JournalPackets.Sync> out) {
        QuestBook book = Quests.book();
        State state = STATES.get(player.getUUID());
        boolean reset = state == null || state.book != book;
        if (reset) {
            state = new State(book);
            STATES.put(player.getUUID(), state);
        }
        JournalView view = JournalView.of(player);

        List<QuestInfo> infos = new ArrayList<>();
        List<DynEntry> dyns = new ArrayList<>();
        Set<String> present = new HashSet<>();
        for (QuestView quest : view.quests()) {
            String id = quest.id();
            present.add(id);
            if (state.infos.get(id) != quest.info()) {
                state.infos.put(id, quest.info());
                infos.add(quest.info());
            }
            if (!quest.dyn().equals(state.dyns.get(id))) {
                state.dyns.put(id, quest.dyn());
                dyns.add(new DynEntry(id, quest.dyn()));
            }
        }
        List<String> removed = new ArrayList<>();
        for (String id : List.copyOf(state.infos.keySet()))
            if (!present.contains(id)) {
                state.infos.remove(id);
                state.dyns.remove(id);
                removed.add(id);
            }

        Optional<List<String>> pins = view.pins().equals(state.pins) ? Optional.empty() : Optional.of(view.pins());
        state.pins = view.pins();
        Optional<Map<String, Component>> givers = view.givers().equals(state.givers) ? Optional.empty() : Optional.of(view.givers());
        state.givers = view.givers();
        Optional<Map<String, ResourceLocation>> skins = view.skins().equals(state.skins) ? Optional.empty() : Optional.of(view.skins());
        state.skins = view.skins();
        Optional<StoryView> story = view.story().equals(state.story) ? Optional.empty() : Optional.of(view.story());
        state.story = view.story();
        Optional<dev.carb.frontierquests.api.view.AlbumView> album = view.album().equals(state.album) ? Optional.empty() : Optional.of(view.album());
        state.album = view.album();
        Optional<TradesView> trades = view.trades().equals(state.trades) ? Optional.empty() : Optional.of(view.trades());
        state.trades = view.trades();
        Optional<HappeningsView> happenings = view.happenings().equals(state.happenings) ? Optional.empty() : Optional.of(view.happenings());
        state.happenings = view.happenings();
        Optional<JournalGivers> journalGivers = view.journalGivers().same(state.journalGivers) ? Optional.empty() : Optional.of(view.journalGivers());
        state.journalGivers = view.journalGivers();
        List<QuestRef> refs = QuestLinks.newRefs(infos, present, state.refs);

        if (!reset && infos.isEmpty() && dyns.isEmpty() && removed.isEmpty() && pins.isEmpty() && givers.isEmpty() && skins.isEmpty() && refs.isEmpty() && story.isEmpty() && album.isEmpty() && trades.isEmpty() && happenings.isEmpty() && journalGivers.isEmpty())
            return false;

        // pages in batches, each with the progress of its quests; everything else rides with the last batch
        List<DynEntry> rest = new ArrayList<>(dyns);
        int sent = 0;
        do {
            List<QuestInfo> chunk = infos.subList(sent, Math.min(infos.size(), sent + BATCH));
            sent += chunk.size();
            boolean last = sent >= infos.size();
            List<DynEntry> chunkDyns = new ArrayList<>();
            if (last) {
                chunkDyns.addAll(rest);
            } else {
                Set<String> ids = new HashSet<>();
                chunk.forEach(q -> ids.add(q.id()));
                rest.removeIf(e -> ids.contains(e.id()) && chunkDyns.add(e));
            }
            out.accept(new JournalPackets.Sync(reset && sent == chunk.size(), List.copyOf(chunk), chunkDyns,
                    last ? removed : List.of(), last ? pins : Optional.empty(), last ? givers : Optional.empty(), last ? skins : Optional.empty(),
                    last ? refs : List.of(), last ? story : Optional.empty(), last ? album : Optional.empty(),
                    last ? trades : Optional.empty(), last ? happenings : Optional.empty(), last ? journalGivers : Optional.empty()));
        } while (sent < infos.size());
        return true;
    }
}
