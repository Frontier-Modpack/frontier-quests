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

final class JournalMemory {
    private static final String BOOKMARK = "journal";

    static @Nullable String lastQuest;
    static int treeScroll, pageScroll;
    static boolean pinnedOnly;
    static boolean completedOpen;
    static boolean storyPastOpen;
    static final Set<String> openPastChapters = new HashSet<>();
    static final Set<String> flippedMissions = new HashSet<>();
    static final Set<String> openGivers = new HashSet<>();
    static final Set<String> openDoneGivers = new HashSet<>();
    static @Nullable String lastAlbumQuest;
    static final Set<String> closedAlbumPages = new HashSet<>();
    static final Set<String> seenPieces = new HashSet<>();
    private static boolean restored;

    private JournalMemory() {}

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
        if (saved.size() > 0 && !saved.has("seenPieces"))
            ClientJournal.album().pages().forEach(JournalMemory::seen);
    }

    static void seen(AlbumView.Page page) {
        seenPieces.addAll(CollectionNotice.found(page, ClientJournal::quest));
    }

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
