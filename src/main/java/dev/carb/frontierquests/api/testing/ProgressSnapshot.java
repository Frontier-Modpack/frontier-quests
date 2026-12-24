package dev.carb.frontierquests.api.testing;

import dev.carb.frontierquests.api.QuestProgressApi;
import dev.carb.frontierquests.progress.QuestProgress;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

public final class ProgressSnapshot {
    private final QuestProgress progress;

    private ProgressSnapshot(QuestProgress progress) {
        this.progress = progress;
    }

    public static ProgressSnapshot empty() {
        return new ProgressSnapshot(new QuestProgress());
    }

    public static ProgressSnapshot load(CompoundTag tag, HolderLookup.Provider registries) {
        return new ProgressSnapshot(QuestProgress.load(tag, registries));
    }

    public ProgressSnapshot reloaded(HolderLookup.Provider registries) {
        return load(progress.save(new CompoundTag(), registries), registries);
    }

    public void setPlayerCounter(UUID player, ResourceLocation counter, long value) {
        progress.setPlayerCounter(player, counter, value);
    }

    public boolean anyPlayerCounter(ResourceLocation counter) {
        return progress.anyPlayerCounter(counter);
    }

    public void forEachCompleted(QuestProgressApi.CompletedVisitor visitor) {
        progress.forEachCompleted(visitor::visit);
    }
}
