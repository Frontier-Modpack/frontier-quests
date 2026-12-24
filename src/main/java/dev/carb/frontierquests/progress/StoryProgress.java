package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.TownChangeState;
import dev.carb.frontierquests.api.event.ChapterOpenedEvent;
import dev.carb.frontierquests.api.event.QuestOfferedEvent;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.story.StoryIndex;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

public final class StoryProgress {
    private static final Map<UUID, Integer> REACHED = new HashMap<>();
    private static final int UNKNOWN = -1;
    private static int byAnyone = UNKNOWN;
    @Nullable
    private static StoryIndex cachedIndex;
    @Nullable
    private static QuestProgress cachedProgress;

    private StoryProgress() {}

    public static void register(IEventBus bus) {
        bus.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer player) {
                QuestProgress prog = QuestProgress.get(player.server);
                post(advanceAll(player.server, prog));
                if (repairMissions(Quests.book(), Quests.book().story(), prog, player.getUUID()))
                    StateHooks.changed(player.server, player.getUUID());
            }
        });
        bus.addListener(OnDatapackSyncEvent.class, e -> {
            if (e.getPlayer() == null)
                post(advanceAll(e.getPlayerList().getServer(), QuestProgress.get(e.getPlayerList().getServer())));
        });
        bus.addListener(ServerStoppedEvent.class, e -> forget());
    }

    static void forget() {
        REACHED.clear();
        byAnyone = UNKNOWN;
        StoryOffers.forget();
    }

    private static void check(StoryIndex index, QuestProgress prog) {
        if (index != cachedIndex || prog != cachedProgress) {
            forget();
            cachedIndex = index;
            cachedProgress = prog;
        }
    }

    public static int reached(QuestProgress prog, UUID player) {
        StoryIndex index = Quests.book().story();
        check(index, prog);
        Integer cached = REACHED.get(player);
        if (cached == null) {
            cached = reached(index, prog.owner(player));
            REACHED.put(player, cached);
        }
        return cached;
    }

    public static int reachedByAnyone(QuestProgress prog) {
        StoryIndex index = Quests.book().story();
        check(index, prog);
        if (byAnyone == UNKNOWN) {
            int best = 0;
            for (UUID owner : prog.ownerIds())
                best = Math.max(best, reached(prog, owner));
            byAnyone = best;
        }
        return byAnyone;
    }

    public static int reached(StoryIndex index, QuestProgress prog, UUID player) {
        return reached(index, prog.owner(player));
    }

    static int reached(StoryIndex index, @Nullable OwnerData owner) {
        if (owner == null || owner.chapter.isEmpty() || index.chapterCount() == 0)
            return 0;
        int at = index.indexOf(owner.chapter);
        if (at == Story.NO_CHAPTER)
            return 0;
        return Math.min(owner.chapterClosed ? at + 1 : at, index.chapterCount());
    }

    public static boolean settled(QuestBook book, QuestProgress prog, UUID player, String questId) {
        QuestState state = prog.state(player, questId);
        if (state != null && state.completions() > 0)
            return true;
        Quest quest = book.quest(questId);
        return quest == null || QuestAvailability.excluded(prog, player, quest);
    }

    public static List<String> openGoals(QuestBook book, StoryIndex index, QuestProgress prog, UUID player, int chapter) {
        List<String> out = new ArrayList<>();
        for (String goal : index.goalsOf(chapter))
            if (!settled(book, prog, player, goal))
                out.add(goal);
        return out;
    }

    public static Set<String> missing(QuestBook book, StoryIndex index, QuestProgress prog, UUID player, int chapter) {
        Set<String> out = new LinkedHashSet<>();
        for (String goal : openGoals(book, index, prog, player, chapter))
            missing(book, prog, player, goal, out);
        return out;
    }

    public static Set<String> missingFor(QuestBook book, QuestProgress prog, UUID player, java.util.Collection<String> ids) {
        Set<String> out = new LinkedHashSet<>();
        for (String id : ids)
            missing(book, prog, player, id, out);
        return out;
    }

    private static void missing(QuestBook book, QuestProgress prog, UUID player, String id, Set<String> out) {
        Quest quest = book.quest(id);
        if (quest == null || out.contains(id) || settled(book, prog, player, id))
            return;
        out.add(id);
        for (String required : StoryIndex.hardRequirements(quest, TownChangeState::earnedBy))
            missing(book, prog, player, required, out);
        for (List<String> group : StoryIndex.branches(quest))
            if (group.stream().noneMatch(branch -> completed(prog, player, branch)))
                for (String branch : group)
                    missing(book, prog, player, branch, out);
    }

    static boolean completed(QuestProgress prog, UUID player, String questId) {
        QuestState state = prog.state(player, questId);
        return state != null && state.completions() > 0;
    }

    static boolean open(QuestProgress prog, UUID player, Quest quest) {
        StoryIndex index = Quests.book().story();
        if (index.chapterCount() == 0)
            return true;
        return openAt(index, quest, quest.townQuest() ? reachedByAnyone(prog) : reached(prog, player));
    }

    public static boolean openAt(StoryIndex index, Quest quest, int reached) {
        if (index.chapterCount() == 0)
            return true;
        int from = opensFrom(index, quest);
        return from != Story.NO_CHAPTER && from <= reached;
    }

    static int opensFrom(StoryIndex index, Quest quest) {
        int chapter = index.chapterOf(quest.id());
        if (chapter != Story.NO_CHAPTER)
            return chapter;
        int from = Math.max(0, index.sideChapterOf(quest.id()));
        if (QuestAvailability.givenByNpc(quest)) {
            int opens = index.opensAt(quest.giver().orElseThrow());
            from = opens == Story.NO_CHAPTER ? Story.NO_CHAPTER : Math.max(from, opens);
        }
        int needed = index.neededFrom(quest.id());
        return needed == Story.NO_CHAPTER ? from : from == Story.NO_CHAPTER ? needed : Math.min(needed, from);
    }

    static boolean takenAsMission(QuestProgress prog, UUID player, Quest quest) {
        QuestBook book = Quests.book();
        StoryIndex index = book.story();
        if (index.chapterCount() == 0)
            return false;
        return missionAt(book, index, prog, player, quest, reached(prog, player), reachedByAnyone(prog));
    }

    private static boolean missionAt(QuestBook book, StoryIndex index, QuestProgress prog, UUID player, Quest quest,
                                     int reached, int town) {
        if (reached >= index.chapterCount())
            return quest.main();
        int chapter = index.chapterOf(quest.id());
        return chapter == reached
                || quest.townQuest() && chapter > reached && chapter <= town
                || missing(book, index, prog, player, reached).contains(quest.id());
    }

    private static int storyChapter(StoryIndex index, String questId) {
        int chapter = index.chapterOf(questId);
        return chapter != Story.NO_CHAPTER ? chapter : index.neededFrom(questId);
    }

    public static boolean repairMissions(QuestBook book, StoryIndex index, QuestProgress prog, UUID player) {
        OwnerData data = prog.owner(player);
        if (data == null || index.chapterCount() == 0)
            return false;
        int reached = reached(index, data);
        int town = townReached(index, prog, reached);
        boolean changed = false;
        for (Map.Entry<String, QuestState> entry : data.quests.entrySet()) {
            QuestState state = entry.getValue();
            if (!state.isActive())
                continue;
            int chapter = storyChapter(index, entry.getKey());
            if (chapter == Story.NO_CHAPTER)
                continue;
            Quest quest = book.quest(entry.getKey());
            if (quest == null)
                continue;
            boolean now = chapter <= reached || missionAt(book, index, prog, player, quest, reached, town);
            if (state.mission() == now)
                continue;
            state.setMission(now);
            changed = true;
        }
        if (changed)
            prog.setDirty();
        return changed;
    }

    public static List<Integer> advance(QuestBook book, StoryIndex index, QuestProgress prog, UUID player) {
        int count = index.chapterCount();
        if (count == 0)
            return List.of();
        OwnerData data = prog.owner(player);
        boolean unknown = data != null && !data.chapter.isEmpty() && index.indexOf(data.chapter) == Story.NO_CHAPTER;
        boolean catchUp = data != null && data.storyCatchUp;
        boolean silent = unknown || catchUp;
        int from = reached(index, data), at = from;
        while (at < count && openGoals(book, index, prog, player, at).isEmpty())
            at++;
        if (catchUp) {
            data.storyCatchUp = false;
            markCatchUpMissions(book, index, prog, player, data, at);
            prog.setDirty();
        }
        if (at == from && !unknown)
            return List.of();
        store(prog.ownerOrCreate(player), index, at);
        prog.setDirty();
        forget();
        if (silent || at == from)
            return List.of();
        List<Integer> opened = new ArrayList<>();
        for (int c = from + 1; c <= at; c++)
            opened.add(c);
        return opened;
    }

    private static void markCatchUpMissions(QuestBook book, StoryIndex index, QuestProgress prog, UUID player,
                                            OwnerData data, int reached) {
        int town = townReached(index, prog, reached);
        for (Map.Entry<String, QuestState> entry : data.quests.entrySet()) {
            QuestState state = entry.getValue();
            if (!state.isActive())
                continue;
            int chapter = storyChapter(index, entry.getKey());
            if (chapter == Story.NO_CHAPTER)
                continue;
            Quest quest = book.quest(entry.getKey());
            if (chapter <= reached || quest != null && missionAt(book, index, prog, player, quest, reached, town))
                state.setMission(true);
        }
    }

    private static int townReached(StoryIndex index, QuestProgress prog, int atLeast) {
        int town = atLeast;
        for (UUID owner : prog.ownerIds())
            town = Math.max(town, reached(index, prog.owner(owner)));
        return town;
    }

    private static int reachable(QuestBook book, StoryIndex index, QuestProgress prog, UUID player, int from) {
        int at = from;
        while (at < index.chapterCount() && openGoals(book, index, prog, player, at).isEmpty())
            at++;
        return at;
    }

    private static void store(OwnerData data, StoryIndex index, int chapter) {
        List<Chapter> chapters = index.story().chapters();
        if (chapter <= 0) {
            data.chapter = "";
            data.chapterClosed = false;
        } else if (chapter < chapters.size()) {
            data.chapter = chapters.get(chapter).id();
            data.chapterClosed = false;
        } else {
            data.chapter = chapters.get(chapters.size() - 1).id();
            data.chapterClosed = true;
        }
    }

    public static List<Event> advanceAll(MinecraftServer server, QuestProgress prog) {
        return advance(server, prog, everybody(server, prog), null);
    }

    private static List<UUID> everybody(MinecraftServer server, QuestProgress prog) {
        Set<UUID> out = new LinkedHashSet<>(prog.ownerIds());
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            out.add(player.getUUID());
        return List.copyOf(out);
    }

    static List<Event> afterChange(MinecraftServer server, QuestProgress prog, UUID owner, Quest quest, boolean ownerToldElsewhere) {
        return advance(server, prog, quest.townQuest() ? everybody(server, prog) : List.of(owner),
                ownerToldElsewhere ? owner : null);
    }

    private static List<Event> advance(MinecraftServer server, QuestProgress prog, List<UUID> owners, @Nullable UUID toldElsewhere) {
        QuestBook book = Quests.book();
        StoryIndex index = book.story();
        if (index.chapterCount() == 0)
            return List.of();
        List<Event> events = new ArrayList<>();
        int townBefore = reachedByAnyone(prog);
        boolean moved = false;
        for (UUID owner : owners) {
            int before = reached(index, prog.owner(owner));
            boolean tell = !owner.equals(toldElsewhere) && server.getPlayerList().getPlayer(owner) != null;
            int target = tell ? reachable(book, index, prog, owner, before) : before;
            List<Quest> candidates = target > before ? openedBetween(book, index, before, target) : List.of();
            Map<String, OfferEvents.Offer> offeredBefore = OfferEvents.offers(server, prog, owner, candidates);
            List<Integer> opened = advance(book, index, prog, owner);
            for (int chapter : opened) {
                Chapter reachedNow = chapter < index.chapterCount() ? index.story().chapters().get(chapter) : null;
                events.add(new ChapterOpenedEvent(server, owner, server.getPlayerList().getPlayer(owner), chapter, reachedNow));
            }
            if (!opened.isEmpty())
                OfferEvents.offers(server, prog, owner, candidates).forEach((id, offer) -> {
                    if (!offeredBefore.containsKey(id) && GiverOffers.shownByGiver(server, prog, owner, null, offer.quest()))
                        events.add(new QuestOfferedEvent(owner, offer.quest()));
                });
            moved |= reached(index, prog.owner(owner)) != before;
        }
        if (moved)
            for (ServerPlayer player : server.getPlayerList().getPlayers())
                StateHooks.changed(server, player.getUUID());
        int townAfter = reachedByAnyone(prog);
        if (!events.isEmpty() && townAfter > townBefore)
            events.addAll(townOffers(server, prog, book, index, townBefore, townAfter));
        return events;
    }

    private static List<Event> townOffers(MinecraftServer server, QuestProgress prog, QuestBook book, StoryIndex index,
                                          int from, int to) {
        List<Event> out = new ArrayList<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            int own = reached(prog, player.getUUID());
            for (int chapter = Math.max(from, own) + 1; chapter <= to && chapter < index.chapterCount(); chapter++)
                for (String id : index.questsOf(chapter)) {
                    Quest quest = book.quest(id);
                    if (quest != null && quest.townQuest() && GiverOffers.offeredNow(player, quest))
                        out.add(new QuestOfferedEvent(player.getUUID(), quest));
                }
        }
        return out;
    }

    public static void post(List<? extends Event> events) {
        for (Event event : events)
            NeoForge.EVENT_BUS.post(event);
    }

    static List<Quest> openedBetween(QuestBook book, StoryIndex index, int from, int to) {
        List<Quest> out = new ArrayList<>();
        for (int chapter = from + 1; chapter <= to && chapter < index.chapterCount(); chapter++) {
            for (String id : index.questsOf(chapter)) {
                Quest quest = book.quest(id);
                if (quest != null)
                    out.add(quest);
            }
            List<String> opened = index.story().chapters().get(chapter).opens();
            for (String giver : opened)
                for (Quest quest : book.byGiver(giver))
                    if (index.chapterOf(quest.id()) == Story.NO_CHAPTER)
                        out.add(quest);
            for (String id : index.sideQuestsOf(chapter)) {
                Quest quest = book.quest(id);
                if (quest != null && quest.giver().map(g -> !opened.contains(g)).orElse(true))
                    out.add(quest);
            }
        }
        return out;
    }

    public static int set(MinecraftServer server, UUID player, int chapter) {
        QuestProgress prog = QuestProgress.get(server);
        QuestBook book = Quests.book();
        StoryIndex index = book.story();
        if (index.chapterCount() == 0)
            return 0;
        OwnerData data = prog.ownerOrCreate(player);
        store(data, index, Math.max(0, Math.min(chapter, index.chapterCount())));
        data.storyCatchUp = false;
        prog.setDirty();
        forget();
        advance(book, index, prog, player);
        for (ServerPlayer online : server.getPlayerList().getPlayers())
            StateHooks.changed(server, online.getUUID());
        return reached(prog, player);
    }
}
