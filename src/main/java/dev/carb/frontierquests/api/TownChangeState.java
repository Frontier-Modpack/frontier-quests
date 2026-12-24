package dev.carb.frontierquests.api;

import java.util.function.BiPredicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

public final class TownChangeState {
    private static volatile BiPredicate<MinecraftServer, ResourceLocation> applied = (server, id) -> false;

    private TownChangeState() {}

    public static void provide(BiPredicate<MinecraftServer, ResourceLocation> test) {
        applied = test;
    }

    public static BiPredicate<MinecraftServer, ResourceLocation> provider() {
        return applied;
    }

    public static boolean applied(MinecraftServer server, ResourceLocation id) {
        return applied.test(server, id);
    }

    private static volatile java.util.function.Predicate<ResourceLocation> known = id -> true;

    public static void provideKnown(java.util.function.Predicate<ResourceLocation> test) {
        known = test;
    }

    public static java.util.function.Predicate<ResourceLocation> knownProvider() {
        return known;
    }

    public static boolean known(ResourceLocation id) {
        return known.test(id);
    }

    private static volatile java.util.function.Function<ResourceLocation, java.util.Optional<String>> earnedBy =
            id -> java.util.Optional.empty();

    public static void provideEarnedBy(java.util.function.Function<ResourceLocation, java.util.Optional<String>> source) {
        earnedBy = source;
    }

    public static java.util.Optional<String> earnedBy(ResourceLocation id) {
        return earnedBy.apply(id);
    }
}
