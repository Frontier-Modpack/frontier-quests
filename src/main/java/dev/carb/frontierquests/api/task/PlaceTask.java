package dev.carb.frontierquests.api.task;

import dev.carb.frontierquests.api.TaskDef;
import net.minecraft.server.level.ServerPlayer;

/**
 * A task done by being somewhere the world itself knows (a biome, a structure, a dimension). Done once there: leaving
 * does not undo it. It is looked at every half second, only for the players who have such a task under way or could
 * still get a quest that starts on one, so {@link #holds} must be cheap and must never load a chunk.
 */
public interface PlaceTask extends TaskDef {
    /** Whether the player stands there now. */
    boolean holds(ServerPlayer player);
}
