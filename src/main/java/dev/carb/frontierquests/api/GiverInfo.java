package dev.carb.frontierquests.api;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public interface GiverInfo {
    String id();

    Component displayName();

    default Optional<ResourceLocation> skin() {
        return Optional.empty();
    }

    default Optional<ResourceLocation> arrivesOn() {
        return Optional.empty();
    }
}
