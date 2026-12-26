package dev.carb.frontierquests.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.carb.frontierquests.api.view.AlbumView;
import dev.carb.frontierquests.api.view.CollectionNotice;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

/**
 * What the journal remembers between openings: the quest last read, the scroll of the tree and of its page, the
 * expanded sections and the pinned-only filter. Kept in statics for the game session and saved to the bookmarks file
 * when the journal closes, read back once per world (see {@link ClientEvents} on logout), so it survives closing the game.
 */
final class JournalMemory {
    private static final String BOOKMARK = "journal";

    static @Nullable String lastQuest;
    static int treeScroll, pageScroll;
    /** Only the pinned quests in the tree; a click on the pinned counter switches it. */
    static boolean pinnedOnly;
    /** The "Done" section is expanded. */
    static boolean completedOpen;
    /** The closed chapters of the story part are listed. */
    static boolean storyPastOpen;
    /** The closed chapters opened on their missions, by the chapter's translation key. */
    static final Set<String> openPastChapters = new HashSet<>();
    /**
     * The story missions and the trades folded or opened against their default (under way open, done folded), as
     * "story:"/"past:" + title key and "trade:"/"trade_done:" + trade id; "trade_freight:" + trade id for its accounts opened.
     */
    static final Set<String> flippedMissions = new HashSet<>();
    /** The expanded giver groups of the tree. */
    static final Set<String> openGivers = new HashSet<>();
    /** The givers open inside the completed section, apart from the ones open above. */
    static final Set<String> openDoneGivers = new HashSet<>();
    /** The Album: the page or piece last read there, and the pages folded shut (every page opens by default). */
    static @Nullable String lastAlbumQuest;
    static final Set<String> closedAlbumPages = new HashSet<>();
    /** The pieces of collections already looked at in the Album: the others have a line in the quests tab. */
    static final Set<String> seenPieces = new HashSet<>();
    private static boolean restored;

    private JournalMemory() {}

    /** Forgets everything, so another world does not inherit it. */
    static void forget() {
        lastQuest = null;
        treeScroll = 0;
        pageScroll = 0;
        openGivers.clear();
        completedOpen = false;
        storyPastOpen = false;
        openPastChapters.clear();
        openDoneGivers.clear();
        flippedMissions.clear();
        lastAlbumQuest = null;
        closedAlbumPages.clear();
        seenPieces.clear();
        pinnedOnly = false;
        restored = false;
    }

    /** Reads the bookmark of this world the first time the journal opens after joining it. */
    static void restore() {
        if (restored)
            return;
        restored = true;
        JsonObject saved = Bookmarks.read(BOOKMARK);
        lastQuest = GsonHelper.getAsString(saved, "quest", null);
        treeScroll = GsonHelper.getAsInt(saved, "treeScroll", 0);
        pageScroll = GsonHelper.getAsInt(saved, "pageScroll", 0);
        completedOpen = GsonHelper.getAsBoolean(saved, "doneOpen", false);
        pinnedOnly = GsonHelper.getAsBoolean(saved, "pinnedOnly", false);
        readSet(saved, "openGivers", openGivers);
        readSet(saved, "openDoneGivers", openDoneGivers);
        storyPastOpen = GsonHelper.getAsBoolean(saved, "storyPastOpen", false);
        readSet(saved, "openPastChapters", openPastChapters);
        readSet(saved, "flippedMissions", flippedMissions);
        lastAlbumQuest = GsonHelper.getAsString(saved, "albumQuest", null);
        readSet(saved, "closedAlbumPages", closedAlbumPages);
        readSet(saved, "seenPieces", seenPieces);
        if (saved.size() > 0 && !saved.has("seenPieces"))      // a journal used before the pieces were counted: nothing is new
            ClientJournal.album().pages().forEach(JournalMemory::seen);
    }

    /** The player looks at this page of the Album: none of the pieces found is new any more. */
    static void seen(AlbumView.Page page) {
        seenPieces.addAll(CollectionNotice.found(page, ClientJournal::quest));
    }

    /** Writes the remembered state to the bookmarks file. */
    static void save() {
        JsonObject state = new JsonObject();
        state.addProperty("quest", lastQuest);
        state.addProperty("treeScroll", treeScroll);
        state.addProperty("pageScroll", pageScroll);
        state.addProperty("doneOpen", completedOpen);
        state.addProperty("pinnedOnly", pinnedOnly);
        state.add("openGivers", writeSet(openGivers));
        state.add("openDoneGivers", writeSet(openDoneGivers));
        state.addProperty("storyPastOpen", storyPastOpen);
        state.add("openPastChapters", writeSet(openPastChapters));
        state.add("flippedMissions", writeSet(flippedMissions));
        state.addProperty("albumQuest", lastAlbumQuest);
        state.add("closedAlbumPages", writeSet(closedAlbumPages));
        state.add("seenPieces", writeSet(seenPieces));
        Bookmarks.write(BOOKMARK, state);
    }

    private static void readSet(JsonObject saved, String key, Set<String> into) {
        into.clear();
        if (saved.get(key) instanceof JsonArray array)
            for (JsonElement element : array)
                if (element.isJsonPrimitive())
                    into.add(element.getAsString());
    }

    private static JsonArray writeSet(Set<String> from) {
        JsonArray array = new JsonArray();
        from.forEach(array::add);
        return array;
    }
}
