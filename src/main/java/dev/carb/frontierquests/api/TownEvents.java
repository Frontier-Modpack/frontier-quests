package dev.carb.frontierquests.api;

import dev.carb.frontierquests.api.view.HappeningsView;
import java.util.List;
import java.util.function.Function;
import net.minecraft.server.MinecraftServer;

public final class TownEvents {
    private static volatile Function<MinecraftServer, List<HappeningsView.Event>> source = server -> List.of();

    private TownEvents() {}

    public static void provide(Function<MinecraftServer, List<HappeningsView.Event>> events) {
        source = events;
    }

    public static Function<MinecraftServer, List<HappeningsView.Event>> provider() {
        return source;
    }

    public static List<HappeningsView.Event> upcoming(MinecraftServer server) {
        return source.apply(server);
    }
}
