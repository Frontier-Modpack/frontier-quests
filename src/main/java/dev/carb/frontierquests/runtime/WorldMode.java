package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.PlayMode;
import dev.carb.frontierquests.api.event.WaitingChangedEvent;
import dev.carb.frontierquests.progress.QuestStates;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The {@link PlayMode} of the world, whether somebody chose it, and the chapters that always wait for everybody
 * ({@code waits_for_all}) in which a player chose to go on without those missing. A world saved before the modes existed
 * has no such data: together, not chosen yet. What the mode means for a quest is in {@link Together}.
 */
public final class WorldMode extends SavedData {
    public static final String NAME = "frontier_play_mode";

    private PlayMode mode = PlayMode.TOGETHER;
    private boolean chosen;
    /** Ids of chapters. Kept only while the mode is separate: together, everybody is waited for again. */
    private final Set<String> goneAhead = new TreeSet<>();

    public static WorldMode get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(WorldMode::new, WorldMode::load, null), NAME);
    }

    public PlayMode mode() {
        return mode;
    }

    /** Whether somebody chose the mode, even the one the world already had. */
    public boolean chosen() {
        return chosen;
    }

    /** Whether a player chose to go on without those missing in this chapter. */
    boolean wentAhead(String chapterId) {
        return goneAhead.contains(chapterId);
    }

    /** Chooses the mode of the world; when it is another than before, the quests, offers and journals follow at once. */
    public static void choose(MinecraftServer server, PlayMode mode) {
        WorldMode data = get(server);
        boolean changed = data.mode != mode;
        if (!changed && data.chosen)
            return;
        data.mode = mode;
        data.chosen = true;
        if (mode == PlayMode.TOGETHER)
            data.goneAhead.clear();
        data.setDirty();
        if (changed)
            waitingChanged(server);
    }

    /** Nobody is waited for in this chapter from now on. */
    static void goAhead(MinecraftServer server, String chapterId) {
        WorldMode data = get(server);
        if (data.goneAhead.add(chapterId)) {
            data.setDirty();
            waitingChanged(server);
        }
    }

    /** The offers and journals are looked at again, then what was only waiting closes. */
    private static void waitingChanged(MinecraftServer server) {
        QuestStates.refreshOffers(server);
        QuestRuntime.settleTogether(server);
        NeoForge.EVENT_BUS.post(new WaitingChangedEvent(server));
    }

    // --- save and load ---

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putString("mode", mode.getSerializedName());
        tag.putBoolean("chosen", chosen);
        ListTag chapters = new ListTag();
        goneAhead.forEach(id -> chapters.add(StringTag.valueOf(id)));
        tag.put("gone_ahead", chapters);
        return tag;
    }

    public static WorldMode load(CompoundTag tag, HolderLookup.Provider registries) {
        WorldMode out = new WorldMode();
        out.read(tag);
        return out;
    }

    /** Puts back what {@link #save} wrote, without telling anybody (loading, game tests). */
    public void read(CompoundTag tag) {
        mode = PlayMode.byId(tag.getString("mode"));
        chosen = tag.getBoolean("chosen");
        goneAhead.clear();
        for (Tag id : tag.getList("gone_ahead", Tag.TAG_STRING))
            goneAhead.add(id.getAsString());
    }
}
