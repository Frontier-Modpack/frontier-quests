package dev.carb.frontierquests.api;

import dev.carb.frontierquests.net.ChapterNotices;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;

/**
 * Holds the chapter card back on the server until something of another mod is over, such as a scene that belongs between
 * two chapters and may only start later. The card held is saved with the player, so neither a logout nor a stop of the
 * server loses it. The client's {@link dev.carb.frontierquests.api.client.ChapterCards} is for what is on the screen now.
 * Server thread only.
 */
public final class ChapterCardHold {
    private ChapterCardHold() {}

    /**
     * The card waits while {@code busy} says true for the player. Register once during setup. It is asked when a chapter
     * opens (after the {@link dev.carb.frontierquests.api.event.ChapterOpenedEvent} listeners of a priority above normal),
     * at each {@link #release}, at login and after a {@code /reload}, so it must say false for what can never happen.
     */
    public static void holdWhile(Predicate<ServerPlayer> busy) {
        ChapterNotices.holdWhile(busy);
    }

    /** What held the card may be over: shows it if one is waiting and nothing else holds it. */
    public static void release(ServerPlayer player) {
        ChapterNotices.release(player);
    }
}
