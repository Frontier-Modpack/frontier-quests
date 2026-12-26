package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.quest.Quest;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

/**
 * Told by {@link QuestStates} whenever the set of ACTIVE quests changes, so the runtime can keep its index of
 * active tasks in step. One listener at a time ({@link QuestStates#setListener}); server thread.
 */
public interface StateListener {
    /** A quest became ACTIVE for the owner (accepted, given, or a repeat started). Idempotent: may repeat. */
    void activated(MinecraftServer server, UUID owner, Quest quest);

    /** A quest stopped being ACTIVE for the owner (completed or abandoned). */
    void deactivated(MinecraftServer server, UUID owner, Quest quest);
}
