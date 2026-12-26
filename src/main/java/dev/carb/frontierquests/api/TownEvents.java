package dev.carb.frontierquests.api;

import dev.carb.frontierquests.api.view.HappeningsView;
import java.util.List;
import java.util.function.Function;
import net.minecraft.server.MinecraftServer;

/**
 * The events of the town's calendar the journal lists under Events. The engine knows nothing of the
 * calendar: the mod that keeps it provides them once at start-up, the next day of each event, and only of those the town
 * already talks about. Asked when a journal is built (the client asks for one each time it opens the journal), never from
 * a tick. Without a provider the journal has only the event quests.
 */
public final class TownEvents {
    private static volatile Function<MinecraftServer, List<HappeningsView.Event>> source = server -> List.of();

    private TownEvents() {}

    public static void provide(Function<MinecraftServer, List<HappeningsView.Event>> events) {
        source = events;
    }

    /** The provider in use (tests wrap it and put it back). */
    public static Function<MinecraftServer, List<HappeningsView.Event>> provider() {
        return source;
    }

    public static List<HappeningsView.Event> upcoming(MinecraftServer server) {
        return source.apply(server);
    }
}
