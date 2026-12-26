package dev.carb.frontierquests.api;

import java.util.function.BiPredicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

/**
 * Whether a change of the world (a town change of Frontier: stones set on Boot Hill, a mine unsealed) already stands
 * in this world. The engine knows nothing of how changes are applied: the mod that applies them provides the test
 * once at start-up. Without a provider no change is ever applied, so a task waiting for one waits.
 */
public final class TownChangeState {
    private static volatile BiPredicate<MinecraftServer, ResourceLocation> applied = (server, id) -> false;

    private TownChangeState() {}

    public static void provide(BiPredicate<MinecraftServer, ResourceLocation> test) {
        applied = test;
    }

    /** The test in use (tests wrap it and put it back). */
    public static BiPredicate<MinecraftServer, ResourceLocation> provider() {
        return applied;
    }

    public static boolean applied(MinecraftServer server, ResourceLocation id) {
        return applied.test(server, id);
    }

    private static volatile java.util.function.Predicate<ResourceLocation> known = id -> true;

    /**
     * Which change ids exist at all (the mod's files), for {@code /fq validate} on {@code requires_change}. Without a
     * provider every id passes, because the engine cannot tell.
     */
    public static void provideKnown(java.util.function.Predicate<ResourceLocation> test) {
        known = test;
    }

    /** The known-id test in use (tests wrap it and put it back). */
    public static java.util.function.Predicate<ResourceLocation> knownProvider() {
        return known;
    }

    public static boolean known(ResourceLocation id) {
        return known.test(id);
    }

    private static volatile java.util.function.Function<ResourceLocation, java.util.Optional<String>> earnedBy =
            id -> java.util.Optional.empty();

    /**
     * Which quest earns each change (the {@code quest} of the mod's change file), for the chapters of the story: a
     * quest that waits for a change ({@code requires_change}) needs that quest first. Without a provider no quest is
     * known, so the chapters count only {@code requires}.
     */
    public static void provideEarnedBy(java.util.function.Function<ResourceLocation, java.util.Optional<String>> source) {
        earnedBy = source;
    }

    /** The quest that earns this change, if the mod that applies changes says so. */
    public static java.util.Optional<String> earnedBy(ResourceLocation id) {
        return earnedBy.apply(id);
    }
}
