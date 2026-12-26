package dev.carb.frontierquests.api;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * The namespace assumed for ids written without one in quest content where the id names something of the content's
 * mod (building sites, map zones, the default site and restoration triggers). {@code minecraft} unless the mod that
 * owns the content sets its own with {@link FrontierQuestsApi#setDefaultNamespace} during mod setup.
 */
public final class DefaultNamespace {
    private static volatile String value = ResourceLocation.DEFAULT_NAMESPACE;

    private DefaultNamespace() {}

    public static String get() {
        return value;
    }

    static void set(String namespace) {
        if (!ResourceLocation.isValidNamespace(namespace))
            throw new IllegalArgumentException("Not a valid namespace: " + namespace);
        value = namespace;
    }

    /** {@code id} with the default namespace when it has none; null if it is not a valid id. */
    @Nullable
    public static ResourceLocation tryParse(String id) {
        return id.indexOf(':') >= 0 ? ResourceLocation.tryParse(id) : ResourceLocation.tryBuild(value, id);
    }

    /** The same as {@link #tryParse}, throwing on an invalid id. */
    public static ResourceLocation parse(String id) {
        return id.indexOf(':') >= 0 ? ResourceLocation.parse(id) : ResourceLocation.fromNamespaceAndPath(value, id);
    }
}
