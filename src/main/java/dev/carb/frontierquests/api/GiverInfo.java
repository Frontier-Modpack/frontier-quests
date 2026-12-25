package dev.carb.frontierquests.api;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public interface GiverInfo {
    String id();

    Component displayName();

    default Optional<ResourceLocation> skin() {
        return Optional.empty();
    }

    default Optional<ItemStack> icon() {
        return Optional.empty();
    }

    default boolean inJournal() {
        return false;
    }

    default Optional<ResourceLocation> arrivesOn() {
        return Optional.empty();
    }
}
