package dev.carb.frontierquests.api;

import dev.carb.frontierquests.api.match.RegistryMatcher;
import net.minecraft.resources.ResourceLocation;

public interface ValidationContext {
    void error(String message);

    void warn(String message);

    void ref(RegistryMatcher<?> matcher);

    void item(ResourceLocation id);

    void quest(String id);

    void giver(String id);
}
