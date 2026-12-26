package dev.carb.frontierquests.api;

import dev.carb.frontierquests.api.match.RegistryMatcher;
import net.minecraft.resources.ResourceLocation;

/** What a definition reports its problems to while the quest book is validated; one context per quest. */
public interface ValidationContext {
    /** Something that makes the quest unable to work as written. */
    void error(String message);

    /** Something suspicious that may still be intended (for instance an item of a mod that is not installed). */
    void warn(String message);

    /** Warns if the id is not registered; tags are not checked (they may not be loaded yet). */
    void ref(RegistryMatcher<?> matcher);

    /** Warns if there is no such item. */
    void item(ResourceLocation id);

    /** Errors if there is no such quest. */
    void quest(String id);

    /** Warns if the giver is not known (checked only when the registered givers are available). */
    void giver(String id);
}
