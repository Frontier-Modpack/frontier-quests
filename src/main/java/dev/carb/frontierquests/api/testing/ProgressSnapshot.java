package dev.carb.frontierquests.api.testing;

import dev.carb.frontierquests.api.QuestProgressApi;
import dev.carb.frontierquests.progress.QuestProgress;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/**
 * A detached quest progress, not the world's: for <b>game tests only</b> that check something against a saved or
 * hand-made history. Reads and writes the same NBT format as the world's {@code frontier_quests} data.
 */
public final class ProgressSnapshot {
    private final QuestProgress progress;

    private ProgressSnapshot(QuestProgress progress) {
        this.progress = progress;
    }

    /** An empty progress. */
    public static ProgressSnapshot empty() {
        return new ProgressSnapshot(new QuestProgress());
    }

    /** A progress read from the saved NBT format ({@code owners}, counters...). */
    public static ProgressSnapshot load(CompoundTag tag, HolderLookup.Provider registries) {
        return new ProgressSnapshot(QuestProgress.load(tag, registries));
    }

    /** This progress saved and read back, as across a restart. */
    public ProgressSnapshot reloaded(HolderLookup.Provider registries) {
        return load(progress.save(new CompoundTag(), registries), registries);
    }

    /** Sets a player's personal counter. */
    public void setPlayerCounter(UUID player, ResourceLocation counter, long value) {
        progress.setPlayerCounter(player, counter, value);
    }

    /** Whether any player has this personal counter above zero. */
    public boolean anyPlayerCounter(ResourceLocation counter) {
        return progress.anyPlayerCounter(counter);
    }

    /** Visits every completion history, as {@link QuestProgressApi#forEachCompleted} does for the world. */
    public void forEachCompleted(QuestProgressApi.CompletedVisitor visitor) {
        progress.forEachCompleted(visitor::visit);
    }
}
