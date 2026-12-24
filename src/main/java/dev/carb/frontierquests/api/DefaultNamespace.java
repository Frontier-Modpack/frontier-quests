package dev.carb.frontierquests.api;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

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

    @Nullable
    public static ResourceLocation tryParse(String id) {
        return id.indexOf(':') >= 0 ? ResourceLocation.tryParse(id) : ResourceLocation.tryBuild(value, id);
    }

    public static ResourceLocation parse(String id) {
        return id.indexOf(':') >= 0 ? ResourceLocation.parse(id) : ResourceLocation.fromNamespaceAndPath(value, id);
    }
}
