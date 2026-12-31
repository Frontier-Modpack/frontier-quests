package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.TownChangeState;
import dev.carb.frontierquests.api.event.ChapterOpenedEvent;
import dev.carb.frontierquests.api.event.QuestOfferedEvent;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.story.Chapter;
import dev.carb.frontierquests.api.story.Story;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.runtime.Together;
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

/**
 * The chapter of the story each player has reached, and the gate it puts on the quests . Server thread only.
 * <ul>
 * <li><b>Settled</b>: a quest completed by the player, or closed to him by a choice ({@code excludes}: his own choice,
 * or anybody's for a quest of the town). A quest that is no longer in the book counts as settled: it never holds a
 * chapter up.</li>
 * <li><b>Reaching</b>: when every goal of the chapter reached is settled, the next chapter is reached, and so on. The
 * chapter never goes down; it is saved by its id ({@link OwnerData#chapter}). The check runs after a quest is finished
 * or taken (for a quest of the town, for every player), at each login and after each {@code /reload}. Who had closed the
 * last chapter written and finds a longer story ({@link #resumes}) reaches the next one when he is online, so
 * he is told of it.</li>
 * <li><b>Gate</b> ({@link #open}, asked by {@link QuestAvailability#requirementsMet} before the rules of other mods):
 * a quest of a chapter after the one reached is closed (for a quest of the town it is enough that one player reached
 * it); a quest of a chapter reached, or of one passed and left behind, stays as its requirements say. A side quest
 * offered by a giver is closed until a chapter reached opens its giver ({@code opens}); a giver no chapter opens keeps
 * them closed. A branch of a
 * {@code requires_any} that a quest of a chapter reached needs ({@link StoryIndex#neededFrom}) is never closed by its
 * giver. A quest outside the missions with a {@code chapter} field ({@link StoryIndex#sideChapterOf}) is closed until
 * that chapter is reached (by anybody for a quest of the town), on top of its giver's rule; a branch needed by a
 * chapter reached stays open all the same. In a world where each player follows their own story the chapter of a
 * {@code together} quest is the player's too ({@link Together#sharesProgress}). Quests that nobody offers (found, started by themselves, hidden, fixed)
 * only follow the chapter rule. Quests
 * already taken are never touched: the gate only reads availability.</li>
 * </ul>
 * The chapter of each player (and the highest of all of them) is kept in a cache, emptied at every change of quest
 * state ({@link StateHooks#changed}), of chapter, of story or of world.
 */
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
            if (e.getPlayer() == null)       // a /reload: the story or the quests may have changed
                post(advanceAll(e.getPlayerList().getServer(), QuestProgress.get(e.getPlayerList().getServer())));
        });
        bus.addListener(ServerStoppedEvent.class, e -> forget());
    }

    // --- the cache ---

    /** Empties the cache (any change of quest state: a choice of the town settles other players' goals too). */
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

    // --- reading ---

    /** The chapter the player has reached, from 0; the number of chapters when he is past the last one written. */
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

    /**
     * Whether the quest belongs to a chapter the player has not reached yet (its mission's, or its {@code chapter}
     * field). False without a story and for a quest of no chapter.
     */
    public static boolean aheadOf(QuestProgress prog, UUID player, Quest quest) {
        StoryIndex index = Quests.book().story();
        int chapter = index.chapterOf(quest.id());
        if (chapter == Story.NO_CHAPTER)
            chapter = index.sideChapterOf(quest.id());
        return chapter != Story.NO_CHAPTER && reached(prog, player) < chapter;
    }

    /** The highest chapter reached by any stored player, online or not (the quests of the town follow it). */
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

    /** The chapter a player has reached in a given story, without the cache (tools and game tests). */
    public static int reached(StoryIndex index, QuestProgress prog, UUID player) {
        return reached(index, prog.owner(player));
    }

    /** The saved chapter read against a story: 0 when none is saved or the chapter saved is no longer in the file. */
    static int reached(StoryIndex index, @Nullable OwnerData owner) {
        if (owner == null || owner.chapter.isEmpty() || index.chapterCount() == 0)
            return 0;
        int at = index.indexOf(owner.chapter);
        if (at == Story.NO_CHAPTER)
            return 0;               // a chapter taken out of the file (or renamed): worked out again from the prologue
        return Math.min(owner.chapterClosed ? at + 1 : at, index.chapterCount());
    }

    /** Whether the player had closed the last chapter written and the story has a chapter after it now, not told to him yet. */
    static boolean resumes(StoryIndex index, @Nullable OwnerData owner) {
        return owner != null && owner.chapterClosed && index.indexOf(owner.chapter) != Story.NO_CHAPTER
                && reached(index, owner) < index.chapterCount();
    }

    /** Whether the quest is completed by the player or closed to him by a choice (see the class comment). */
    public static boolean settled(QuestBook book, QuestProgress prog, UUID player, String questId) {
        QuestState state = prog.state(player, questId);
        if (state != null && state.completions() > 0)
            return true;
        Quest quest = book.quest(questId);
        return quest == null || QuestAvailability.excluded(prog, player, quest);
    }

    /** The goals of the chapter that are not settled yet, in order. */
    public static List<String> openGoals(QuestBook book, StoryIndex index, QuestProgress prog, UUID player, int chapter) {
        List<String> out = new ArrayList<>();
        for (String goal : index.goalsOf(chapter))
            if (!settled(book, prog, player, goal))
                out.add(goal);
        return out;
    }

    /**
     * What the goals of the chapter still need, goals included: the quests not completed on the way to each goal not
     * settled, through hard requirements (past chapters too) and, while no branch of a {@code requires_any} is completed,
     * every branch not closed by a choice. The same as {@code missing}; the missions read it.
     */
    public static Set<String> missing(QuestBook book, StoryIndex index, QuestProgress prog, UUID player, int chapter) {
        Set<String> out = new LinkedHashSet<>();
        for (String goal : openGoals(book, index, prog, player, chapter))
            missing(book, prog, player, goal, out);
        return out;
    }

    /** What these quests still need, themselves included, the same way as {@link #missing} (the goals of one mission). */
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

    /** Whether the player completed the quest (a branch of a {@code requires_any} closes its group only when done). */
    static boolean completed(QuestProgress prog, UUID player, String questId) {
        QuestState state = prog.state(player, questId);
        return state != null && state.completions() > 0;
    }

    // --- the gate ---

    /**
     * The chapter gate on one quest for one player (see the class comment). True when the story is empty. {@code shared}:
     * the chapter reached by anybody counts ({@link Together#sharesProgress}).
     */
    static boolean open(QuestProgress prog, UUID player, Quest quest, boolean shared) {
        StoryIndex index = Quests.book().story();
        if (index.chapterCount() == 0)
            return true;
        return openAt(index, quest, shared ? reachedByAnyone(prog) : reached(prog, player));
    }

    /**
     * {@link #open} for a chapter given ({@code reached}: the player's, or the furthest of the town for a quest of the
     * town), without the cache: the tools and the game tests ask it over a story of their own.
     */
    public static boolean openAt(StoryIndex index, Quest quest, int reached) {
        if (index.chapterCount() == 0)
            return true;
        int from = opensFrom(index, quest);
        return from != Story.NO_CHAPTER && from <= reached;
    }

    /**
     * The first chapter in which the gate lets this quest out: its mission's; else the later of its {@code
     * chapter} field and the chapter that opens its giver, or the chapter that
     * needs it as a branch if that comes first. {@link Story#NO_CHAPTER} when no chapter ever does.
     */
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

    /**
     * Whether a quest taken now is a mission of the story: in the chapter reached, or still needed by one of its goals
     * (a quest left behind in a chapter passed, a branch of a {@code requires_any}), or a quest of the town of a chapter a
     * companion reached ({@link StoryOffers}: it is offered as a mission too, or joined from the journal). Past the last chapter written, a
     * {@code main} quest. Saved with the quest ({@link QuestState#mission}), it stays a mission after the chapter changes.
     */
    static boolean takenAsMission(QuestProgress prog, UUID player, Quest quest) {
        QuestBook book = Quests.book();
        StoryIndex index = book.story();
        if (index.chapterCount() == 0)
            return false;
        return missionAt(book, index, prog, player, quest, reached(prog, player), reachedByAnyone(prog));
    }

    /** {@link #takenAsMission} with the chapters given: the player's ({@code reached}) and the furthest of the town. */
    private static boolean missionAt(QuestBook book, StoryIndex index, QuestProgress prog, UUID player, Quest quest,
                                     int reached, int town) {
        if (reached >= index.chapterCount())
            return quest.main();
        int chapter = index.chapterOf(quest.id());
        return chapter == reached
                || quest.townQuest() && chapter > reached && chapter <= town
                || missing(book, index, prog, player, reached).contains(quest.id());
    }

    /**
     * The chapter from which a quest belongs to the story: its own, or for a quest in no chapter the first chapter that
     * needs it ({@link StoryIndex#neededFrom}); {@link Story#NO_CHAPTER} for a side quest.
     */
    private static int storyChapter(StoryIndex index, String questId) {
        int chapter = index.chapterOf(questId);
        return chapter != Story.NO_CHAPTER ? chapter : index.neededFrom(questId);
    }

    /**
     * Puts the mission mark right on one player's quests when the story changed under them. Run at each login, over
     * the book and story given (game tests); returns whether anything changed.
     * <ul>
     * <li><b>Cleared</b> on a quest under way that belongs to a chapter he has not reached and that the story would not
     * give him as a mission now ({@link #takenAsMission}): the mark an older version put on them. A quest taken as a mission in a chapter reached or passed keeps it (the chapter never goes down).</li>
     * <li><b>Set</b> on a side quest under way that has become a quest of the story, when it belongs to the
     * chapter he reached or
     * to one before it, or the story would give it to him as a mission now. A quest of a later chapter stays side work until he gets there; a quest
     * done keeps its mark (the story view lists it under its mission all the same).</li>
     * </ul>
     */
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

    // --- reaching chapters ---

    /**
     * Brings one player to the chapter his quests reach; returns the chapters newly reached, in order, empty when none
     * or when the move is silent: the chapter saved has left the file. The first one of a player whose story goes on
     * ({@link #resumes}) is the chapter after the one he had closed, returned once.
     */
    public static List<Integer> advance(QuestBook book, StoryIndex index, QuestProgress prog, UUID player) {
        int count = index.chapterCount();
        if (count == 0)
            return List.of();
        OwnerData data = prog.owner(player);
        boolean unknown = data != null && !data.chapter.isEmpty() && index.indexOf(data.chapter) == Story.NO_CHAPTER;
        boolean resumed = resumes(index, data);
        int from = reached(index, data), at = reachable(book, index, prog, player, from);
        if (at == from && !unknown && !resumed)
            return List.of();
        store(prog.ownerOrCreate(player), index, at);
        prog.setDirty();
        forget();
        if (unknown)
            return List.of();
        List<Integer> opened = new ArrayList<>();
        for (int c = resumed ? from : from + 1; c <= at; c++)
            opened.add(c);
        return opened;
    }

    /** The furthest chapter of any stored player read against this story, at least {@code atLeast} (without the cache). */
    private static int townReached(StoryIndex index, QuestProgress prog, int atLeast) {
        int town = atLeast;
        for (UUID owner : prog.ownerIds())
            town = Math.max(town, reached(index, prog.owner(owner)));
        return town;
    }

    /** The chapter the player's quests reach from {@code from}, without moving him (what {@link #advance} will do). */
    private static int reachable(QuestBook book, StoryIndex index, QuestProgress prog, UUID player, int from) {
        int at = from;
        while (at < index.chapterCount() && openGoals(book, index, prog, player, at).isEmpty())
            at++;
        return at;
    }

    /** Saves the chapter by its id: past the last one, the last one closed. */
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

    /**
     * Brings every stored player to his chapter (at login, after a reload); returns the events to post. The journals of
     * the players online are synced again when anybody moved (the quests of the town follow the highest chapter).
     */
    public static List<Event> advanceAll(MinecraftServer server, QuestProgress prog) {
        return advance(server, prog, everybody(server, prog), null, null);
    }

    /** Every stored player, and the players online who have nothing stored yet (a choice of the town moves them too). */
    private static List<UUID> everybody(MinecraftServer server, QuestProgress prog) {
        Set<UUID> out = new LinkedHashSet<>(prog.ownerIds());
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            out.add(player.getUUID());
        return List.copyOf(out);
    }

    /**
     * After a change of one player's quests: the player, and for a quest of the town everybody (a choice of the town
     * closes the other way for all of them). Returns the events to post once the change is told.
     */
    static List<Event> afterChange(MinecraftServer server, QuestProgress prog, UUID owner, Quest quest, boolean ownerToldElsewhere) {
        return advance(server, prog, quest.townQuest() ? everybody(server, prog) : List.of(owner),
                owner, ownerToldElsewhere ? owner : null);
    }

    /**
     * The events of a move: a {@link ChapterOpenedEvent} for each chapter a player reached (none for a silent move), and
     * when the furthest chapter of the town went up, a {@link QuestOfferedEvent} for each player online who has not
     * reached it himself, for every quest of the town of those chapters he is offered now. Each player online
     * who reached a chapter also hears of the quests it opened for him (its
     * own quests and the side quests of the givers it opens), as when his own quest closes the chapter: so a companion
     * moved on by a choice of the town made by somebody else gets the toasts of his chapter. {@code toldElsewhere}: the
     * player whose new quests the caller announces itself ({@link QuestTransitions#complete}), or null.
     * {@code actor}: the player whose quest changed, or null. A player offline whose story goes on is left where he is
     * until he comes in: the chapter that was not there when he left is told to him, once.
     */
    private static List<Event> advance(MinecraftServer server, QuestProgress prog, List<UUID> owners, @Nullable UUID actor,
                                       @Nullable UUID toldElsewhere) {
        QuestBook book = Quests.book();
        StoryIndex index = book.story();
        if (index.chapterCount() == 0)
            return List.of();
        List<Event> events = new ArrayList<>();
        int townBefore = reachedByAnyone(prog);
        boolean moved = false;
        for (UUID owner : owners) {
            ServerPlayer online = server.getPlayerList().getPlayer(owner);
            boolean resumed = resumes(index, prog.owner(owner));
            if (resumed && online == null && !owner.equals(actor))
                continue;
            int before = reached(index, prog.owner(owner));
            boolean tell = !owner.equals(toldElsewhere) && online != null;
            int target = tell ? reachable(book, index, prog, owner, before) : before;
            // the chapter a story goes on with is open already (reached counts it), but nobody has told him of its quests
            int known = resumed ? before - 1 : before;
            List<Quest> candidates = tell && target > known ? openedBetween(book, index, known, target) : List.of();
            Map<String, OfferEvents.Offer> offeredBefore = resumed ? Map.of() : OfferEvents.offers(server, prog, owner, candidates);
            List<Integer> opened = advance(book, index, prog, owner);
            for (int chapter : opened) {
                Chapter reachedNow = chapter < index.chapterCount() ? index.story().chapters().get(chapter) : null;
                events.add(new ChapterOpenedEvent(server, owner, online, chapter, reachedNow, resumed && chapter == before));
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

    /** The toasts of the quests of the town that chapters {@code from + 1 .. to} opened, for the players behind. */
    private static List<Event> townOffers(MinecraftServer server, QuestProgress prog, QuestBook book, StoryIndex index,
                                          int from, int to) {
        List<Event> out = new ArrayList<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            int own = reached(prog, player.getUUID());
            for (int chapter = Math.max(from, own) + 1; chapter <= to && chapter < index.chapterCount(); chapter++)
                for (String id : index.questsOf(chapter)) {
                    Quest quest = book.quest(id);
                    if (quest != null && Together.sharesProgress(server, quest) && GiverOffers.offeredNow(player, quest))
                        out.add(new QuestOfferedEvent(player.getUUID(), quest));
                }
        }
        return out;
    }

    // --- the chapter card kept for later (net/ChapterNotices) ---

    /** Whether the card of the chapter reached still has to be shown to this player. */
    public static boolean cardHeld(QuestProgress prog, UUID player) {
        OwnerData data = prog.owner(player);
        return data != null && data.chapterCardHeld;
    }

    /** Keeps the card of the chapter reached for later, saved with the player, or drops the mark once it is shown. */
    public static void holdCard(QuestProgress prog, UUID player, boolean held) {
        if (cardHeld(prog, player) == held)
            return;
        prog.ownerOrCreate(player).chapterCardHeld = held;
        prog.setDirty();
    }

    /** Posts the events of {@link #advanceAll} or {@link #afterChange}. */
    public static void post(List<? extends Event> events) {
        for (Event event : events)
            NeoForge.EVENT_BUS.post(event);
    }

    /**
     * The quests a move from chapter {@code from} to {@code to} may have opened: those of the chapters reached and the
     * side quests of the givers they open, and the side jobs those chapters let out ({@code chapter}). The
     * caller checks which are offered now (for the offer toasts).
     */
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
                    out.add(quest);     // those of a giver opened here are in already
            }
        }
        return out;
    }

    /**
     * Sets a player's chapter by hand ({@code /fq story set}), then brings it up to what his quests reach, silently.
     * Returns the chapter he is in afterwards. This is the only way a chapter goes down.
     */
    public static int set(MinecraftServer server, UUID player, int chapter) {
        QuestProgress prog = QuestProgress.get(server);
        QuestBook book = Quests.book();
        StoryIndex index = book.story();
        if (index.chapterCount() == 0)
            return 0;
        OwnerData data = prog.ownerOrCreate(player);
        store(data, index, Math.max(0, Math.min(chapter, index.chapterCount())));
        prog.setDirty();
        forget();
        advance(book, index, prog, player);
        for (ServerPlayer online : server.getPlayerList().getPlayers())
            StateHooks.changed(server, online.getUUID());
        return reached(prog, player);
    }
}
