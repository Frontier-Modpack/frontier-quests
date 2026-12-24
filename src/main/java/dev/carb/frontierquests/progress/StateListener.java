package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.quest.Quest;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

public interface StateListener {
    void activated(MinecraftServer server, UUID owner, Quest quest);

    void deactivated(MinecraftServer server, UUID owner, Quest quest);
}
