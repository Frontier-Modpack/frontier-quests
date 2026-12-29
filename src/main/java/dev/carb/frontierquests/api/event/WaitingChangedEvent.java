package dev.carb.frontierquests.api.event;

import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.Event;

/**
 * Posted on {@code NeoForge.EVENT_BUS} when the shared quests may wait for other players than before without anybody taking
 * one: the {@link dev.carb.frontierquests.api.PlayMode} of the world changed, or a player chose to go on without those
 * missing. A mod that held back a change of the world because of {@code FrontierQuestsApi#everybodyOnBoard} asks again
 * here. The quests that were only waiting are closed already.
 */
public final class WaitingChangedEvent extends Event {
    private final MinecraftServer server;

    public WaitingChangedEvent(MinecraftServer server) {
        this.server = server;
    }

    public MinecraftServer getServer() {
        return server;
    }
}
